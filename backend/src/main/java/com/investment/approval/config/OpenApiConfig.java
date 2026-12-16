package com.investment.approval.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI investmentApprovalOpenApi() {
        return new OpenAPI()
            .info(new Info()
                .title("Investment Application Approval API")
                .version("v1")
                .description("""
                    Authenticate with HTTP Basic using Authorize.
                    To execute a write, first call GET /api/v1/csrf and copy its token
                    into X-CSRF-TOKEN. Keep the same browser session.
                    Requesters create applications; approvers record decisions.
                    Approvers can read all applications; other requesters see only their own.
                    A user may have both roles, but cannot decide on their own application.
                    """))
            .components(new Components()
                .addSecuritySchemes("basicAuth", new SecurityScheme()
                    .type(SecurityScheme.Type.HTTP)
                    .scheme("basic")
                    .description("Database-backed username and password")))
            .addSecurityItem(new SecurityRequirement().addList("basicAuth"));
    }

    /**
     * Describes existing security requirements; does not configure or bypass
     * Spring Security. The CSRF header is an ordinary required operation
     * parameter, not a second authentication mechanism.
     */
    @Bean
    public OpenApiCustomizer investmentApiCustomizer() {
        return openApi -> {
            if (openApi.getPaths() == null) {
                return;
            }

            // Document business endpoints, not Actuator or internal error handlers.
            openApi.getPaths().entrySet().removeIf(
                entry -> !entry.getKey().startsWith("/api/v1/"));

            openApi.getPaths().values().forEach(path -> {
                path.readOperations().forEach(operation -> {
                    if (operation.getResponses() == null) {
                        operation.setResponses(new ApiResponses());
                    }
                    operation.getResponses().putIfAbsent("401", new ApiResponse()
                        .description("Missing or invalid HTTP Basic credentials"));
                    operation.getResponses().putIfAbsent("403", new ApiResponse()
                        .description("Insufficient permissions or missing/invalid CSRF token on writes"));
                });

                if (path.getPost() != null) {
                    path.getPost().addParametersItem(new Parameter()
                        .name("X-CSRF-TOKEN")
                        .in("header")
                        .required(true)
                        .description("Token obtained from GET /api/v1/csrf in the same session")
                        .schema(new StringSchema()));
                }
            });
        };
    }
}
