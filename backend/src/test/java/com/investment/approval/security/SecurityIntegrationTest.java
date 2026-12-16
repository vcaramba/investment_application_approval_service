package com.investment.approval.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.JdbcUserDetailsManager;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
    "spring.datasource.password=test-only",
    "spring.rabbitmq.password=test-only",
    "management.health.rabbit.enabled=false",
    "app.outbox.enabled=false"
})
@AutoConfigureMockMvc
@Import(SecurityIntegrationTest.PostgresConfiguration.class)
@Transactional
class SecurityIntegrationTest {

    private static final String PASSWORD = "Integration-test-only!";
    private static final String REQUESTER = "security-requester";
    private static final String OTHER_REQUESTER = "security-other-requester";
    private static final String APPROVER = "security-approver";
    private static final String DUAL_ROLE_USER = "security-dual-role";

    @Autowired private MockMvc mvc;
    @Autowired private JdbcUserDetailsManager users;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ObjectMapper mapper;

    @TestConfiguration(proxyBeanMethods = false)
    static class PostgresConfiguration {
        @Bean
        @ServiceConnection
        PostgreSQLContainer<?> securityPostgres() {
            return new PostgreSQLContainer<>("postgres:17.6");
        }
    }

    @BeforeEach
    void createFixtures() {
        // Real PostgreSQL rows and BCrypt hashes; independent of the demo SQL file.
        createUser(REQUESTER, "REQUESTER");
        createUser(OTHER_REQUESTER, "REQUESTER");
        createUser(APPROVER, "APPROVER");
    }

    @Test
    void shouldExposeSwaggerUiWithoutExposingProtectedApi() throws Exception {
        mvc.perform(get("/swagger-ui.html"))
            .andExpect(status().is3xxRedirection());
        mvc.perform(get("/swagger-ui/index.html"))
            .andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs/swagger-config"))
            .andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs"))
            .andExpect(status().isOk());

        mvc.perform(get("/api/v1/applications"))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/csrf"))
            .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/applications")
                .with(httpBasic(REQUESTER, PASSWORD))
                .contentType(MediaType.APPLICATION_JSON).content(applicationJson()))
            .andExpect(status().isForbidden());
    }

    @Test
    void shouldDocumentBasicAuthenticationAndCsrfOnBothWrites() throws Exception {
        MvcResult result = mvc.perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.components.securitySchemes.basicAuth.type").value("http"))
            .andExpect(jsonPath("$.components.securitySchemes.basicAuth.scheme").value("basic"))
            .andExpect(jsonPath("$.security[0].basicAuth").isArray())
            .andReturn();

        JsonNode paths = mapper.readTree(result.getResponse().getContentAsString()).path("paths");
        assertThat(paths.size()).isEqualTo(7);
        assertThat(paths.path("/api/v1/me").has("get")).isTrue();
        assertThat(paths.path("/api/v1/csrf").has("get")).isTrue();
        assertThat(paths.path("/api/v1/categories").has("get")).isTrue();
        assertThat(paths.path("/api/v1/categories/{id}/cost-centers").has("get")).isTrue();
        assertThat(paths.path("/api/v1/applications/{id}").has("get")).isTrue();

        JsonNode collection = paths.path("/api/v1/applications");
        JsonNode create = collection.path("post");
        JsonNode decide = paths.path("/api/v1/applications/{id}/decisions").path("post");

        for (JsonNode write : new JsonNode[] {create, decide}) {
            assertThat(hasRequiredCsrfHeader(write)).isTrue();
            assertThat(write.path("responses").has("401")).isTrue();
            assertThat(write.path("responses").has("403")).isTrue();
            JsonNode responseContent = write.path("responses").path("201").path("content");
            assertThat(responseContent.size()).isPositive();
            assertThat(responseContent.elements().next().path("schema").isObject()).isTrue();
            assertThat(write.path("requestBody").path("content").has("application/json"))
                .isTrue();
        }

        assertThat(hasRequiredCsrfHeader(collection.path("get"))).isFalse();
        assertThat(hasRequiredCsrfHeader(paths.path("/api/v1/csrf").path("get"))).isFalse();
    }

    @Test
    void shouldRecordDecisionUsingRealCsrfTokenAndRejectInvalidToken() throws Exception {
        long id = createApplicationAs(REQUESTER);
        MvcResult csrfResult = mvc.perform(get("/api/v1/csrf")
                .with(httpBasic(APPROVER, PASSWORD)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.headerName").value("X-CSRF-TOKEN"))
            .andExpect(jsonPath("$.token").isNotEmpty())
            .andReturn();

        MockHttpSession session = (MockHttpSession) csrfResult.getRequest().getSession(false);
        assertThat(session).isNotNull();
        JsonNode token = mapper.readTree(csrfResult.getResponse().getContentAsString());
        String header = token.path("headerName").asText();
        String value = token.path("token").asText();
        String body = """
            {"decision":"REJECT","comment":"Budget unavailable"}
            """;

        mvc.perform(post("/api/v1/applications/{id}/decisions", id)
                .session(session).with(httpBasic(APPROVER, PASSWORD))
                .header(header, "invalid-token")
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isForbidden());

        mvc.perform(post("/api/v1/applications/{id}/decisions", id)
                .with(httpBasic(APPROVER, PASSWORD))
                .header(header, value)
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isForbidden());

        mvc.perform(post("/api/v1/applications/{id}/decisions", id)
                .session(session).with(httpBasic(APPROVER, PASSWORD))
                .header(header, value)
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("REJECTED"))
            .andExpect(jsonPath("$.decision.comment").value("Budget unavailable"));
    }

    private boolean hasRequiredCsrfHeader(JsonNode operation) {
        for (JsonNode parameter : operation.path("parameters")) {
            if ("X-CSRF-TOKEN".equals(parameter.path("name").asText())
                    && "header".equals(parameter.path("in").asText())
                    && parameter.path("required").asBoolean()) {
                return true;
            }
        }
        return false;
    }

    @Test
    void shouldRequireAuthenticationAndRejectWrongPassword() throws Exception {
        mvc.perform(get("/api/v1/me"))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/me").with(httpBasic(REQUESTER, "wrong-password")))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/me").with(httpBasic("unknown-user", PASSWORD)))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldReturnDatabaseIdentityAndRole() throws Exception {
        mvc.perform(get("/api/v1/me").with(httpBasic(REQUESTER, PASSWORD)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.username").value(REQUESTER))
            .andExpect(jsonPath("$.roles.length()").value(1))
            .andExpect(jsonPath("$.roles[0]").value("REQUESTER"))
            .andExpect(jsonPath("$.password").doesNotExist());

        String hash = jdbc.queryForObject(
            "SELECT password FROM users WHERE username = ?", String.class, REQUESTER);
        assertThat(hash).isNotEqualTo(PASSWORD);
        assertThat(passwordEncoder.matches(PASSWORD, hash)).isTrue();
    }

    @Test
    void shouldAllowNewApproverAndRejectDisabledAccountWithoutRestart() throws Exception {
        String newApprover = "security-new-approver";
        createUser(newApprover, "APPROVER");
        mvc.perform(get("/api/v1/me").with(httpBasic(newApprover, PASSWORD)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.roles[0]").value("APPROVER"));

        jdbc.update("UPDATE users SET enabled = FALSE WHERE username = ?", newApprover);
        mvc.perform(get("/api/v1/me").with(httpBasic(newApprover, PASSWORD)))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldDenyActionsForWrongRoleEvenWithValidCsrfToken() throws Exception {
        mvc.perform(post("/api/v1/applications")
                .with(httpBasic(APPROVER, PASSWORD)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(applicationJson()))
            .andExpect(status().isForbidden());

        mvc.perform(post("/api/v1/applications/1/decisions")
                .with(httpBasic(REQUESTER, PASSWORD)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"decision":"APPROVE"}
                    """))
            .andExpect(status().isForbidden());
    }

    @Test
    void shouldRejectWriteWithoutCsrfAndRequireBasicAuthOnEveryRequest() throws Exception {
        MvcResult csrfResult = mvc.perform(get("/api/v1/csrf")
                .with(httpBasic(REQUESTER, PASSWORD)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.token").isNotEmpty())
            .andReturn();

        MockHttpSession session = (MockHttpSession) csrfResult.getRequest().getSession(false);
        assertThat(session).isNotNull();

        mvc.perform(get("/api/v1/me").session(session))
            .andExpect(status().isUnauthorized());

        mvc.perform(post("/api/v1/applications").session(session)
                .with(httpBasic(REQUESTER, PASSWORD))
                .contentType(MediaType.APPLICATION_JSON).content(applicationJson()))
            .andExpect(status().isForbidden());

        // Use the real token returned by the API, not Spring Security's test helper.
        JsonNode token = mapper.readTree(csrfResult.getResponse().getContentAsString());
        mvc.perform(post("/api/v1/applications").session(session)
                .with(httpBasic(REQUESTER, PASSWORD))
                .header(token.get("headerName").asText(), token.get("token").asText())
                .contentType(MediaType.APPLICATION_JSON).content(applicationJson()))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.requester").value(REQUESTER));
    }

    @Test
    void shouldEnforceOwnershipAndAllowApproverToDecide() throws Exception {
        MvcResult created = mvc.perform(post("/api/v1/applications")
                .with(httpBasic(REQUESTER, PASSWORD)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(applicationJson()))
            .andExpect(status().isCreated())
            .andReturn();
        long id = mapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(get("/api/v1/applications")
                .with(httpBasic(OTHER_REQUESTER, PASSWORD)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(0));

        mvc.perform(get("/api/v1/applications/{id}", id).with(httpBasic(APPROVER, PASSWORD)))
            .andExpect(status().isOk());

        mvc.perform(post("/api/v1/applications/{id}/decisions", id)
                .with(httpBasic(APPROVER, PASSWORD)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"decision":"APPROVE"}
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("APPROVED"))
            .andExpect(jsonPath("$.decision.approver").value(APPROVER));

        mvc.perform(get("/api/v1/applications/{id}", id)
                .with(httpBasic(OTHER_REQUESTER, PASSWORD)))
            .andExpect(status().isNotFound());
    }

    @Test
    void shouldExposeOnlyPublicHealthAndRestrictMetrics() throws Exception {
        mvc.perform(get("/actuator/health"))
            .andExpect(status().isOk());
        mvc.perform(get("/actuator/metrics").with(httpBasic(REQUESTER, PASSWORD)))
            .andExpect(status().isForbidden());
        mvc.perform(get("/actuator/metrics").with(httpBasic(APPROVER, PASSWORD)))
            .andExpect(status().isOk());
    }

    @Test
    void shouldAllowDualRoleUserToCreateApplication() throws Exception {
        createUser(DUAL_ROLE_USER, "REQUESTER", "APPROVER");

        mvc.perform(get("/api/v1/me").with(httpBasic(DUAL_ROLE_USER, PASSWORD)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.username").value(DUAL_ROLE_USER))
            .andExpect(jsonPath("$.roles.length()").value(2))
            .andExpect(jsonPath("$.roles[0]").value("APPROVER"))
            .andExpect(jsonPath("$.roles[1]").value("REQUESTER"));

        createApplicationAs(DUAL_ROLE_USER);
    }

    @Test
    void shouldAllowDualRoleUserToApproveAnotherUsersApplication() throws Exception {
        createUser(DUAL_ROLE_USER, "REQUESTER", "APPROVER");
        long id = createApplicationAs(REQUESTER);

        mvc.perform(post("/api/v1/applications/{id}/decisions", id)
                .with(httpBasic(DUAL_ROLE_USER, PASSWORD)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"decision":"APPROVE"}
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("APPROVED"))
            .andExpect(jsonPath("$.receivedApprovals").value(1))
            .andExpect(jsonPath("$.decision.approver").value(DUAL_ROLE_USER));
    }

    @ParameterizedTest
    @ValueSource(strings = {"APPROVE", "REJECT"})
    void shouldPreventDualRoleUserFromDecidingOnOwnApplication(String decision)
            throws Exception {
        createUser(DUAL_ROLE_USER, "REQUESTER", "APPROVER");
        long id = createApplicationAs(DUAL_ROLE_USER);

        // Valid credentials, APPROVER role, valid CSRF token and valid payload:
        // the refusal must come from the business-level self-decision rule.
        mvc.perform(post("/api/v1/applications/{id}/decisions", id)
                .with(httpBasic(DUAL_ROLE_USER, PASSWORD)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"decision":"%s"}
                    """.formatted(decision)))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.detail")
                .value("Requesters cannot decide on their own applications"));

        // The rejected operation must not change the IA or record a decision.
        assertThat(jdbc.queryForObject(
            "SELECT status FROM investment_applications WHERE id = ?", String.class, id))
            .isEqualTo("PENDING");
        assertThat(jdbc.queryForObject(
            "SELECT COUNT(*) FROM decisions WHERE application_id = ?", Long.class, id))
            .isZero();
    }

    private long createApplicationAs(String username) throws Exception {
        MvcResult created = mvc.perform(post("/api/v1/applications")
                .with(httpBasic(username, PASSWORD)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(applicationJson()))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.requester").value(username))
            .andExpect(jsonPath("$.status").value("PENDING"))
            .andReturn();
        return mapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();
    }

    private void createUser(String username, String... roles) {
        users.createUser(User.withUsername(username)
            .password(passwordEncoder.encode(PASSWORD))
            .roles(roles)
            .build());
    }

    private String applicationJson() {
        // Use the existing Flyway reference data rather than assuming generated IDs.
        Long categoryId = jdbc.queryForObject(
            "SELECT id FROM categories WHERE name = 'IT'", Long.class);
        Long costCenterId = jdbc.queryForObject(
            "SELECT id FROM cost_centers WHERE category_id = ? AND name = 'Infrastructure'",
            Long.class, categoryId);
        return """
            {"title":"Security test", "description":"Integration fixture",
             "amount":500.00,"currency":"EUR","categoryId":%d,"costCenterId":%d}
            """.formatted(categoryId, costCenterId);
    }
}
