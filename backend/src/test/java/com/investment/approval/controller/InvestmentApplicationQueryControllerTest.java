package com.investment.approval.controller;

import com.investment.approval.domain.ApplicationStatus;
import com.investment.approval.domain.DecisionType;
import com.investment.approval.dto.CategoryResponse;
import com.investment.approval.dto.CostCenterResponse;
import com.investment.approval.dto.DecisionResponse;
import com.investment.approval.dto.InvestmentApplicationDetailsResponse;
import com.investment.approval.dto.InvestmentApplicationResponse;
import com.investment.approval.dto.PageResponse;
import com.investment.approval.exception.GlobalExceptionHandler;
import com.investment.approval.exception.InvalidRequestException;
import com.investment.approval.exception.ResourceNotFoundException;
import com.investment.approval.service.InvestmentApplicationQueryService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class InvestmentApplicationQueryControllerTest {

    private static final String PATH = "/api/v1/applications";
    private InvestmentApplicationQueryService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(InvestmentApplicationQueryService.class);
        mvc = MockMvcBuilders
            .standaloneSetup(new InvestmentApplicationQueryController(service))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    }

    private Authentication auth(String username, String role) {
        return new UsernamePasswordAuthenticationToken(
            username, null, List.of(new SimpleGrantedAuthority(role))
        );
    }

    private InvestmentApplicationResponse application() {
        return new InvestmentApplicationResponse(
            42L, "New laptops", "Replacement", new BigDecimal("2000"), "EUR",
            new CategoryResponse(1L, "IT"),
            new CostCenterResponse(2L, "Hardware", 1L),
            "requester1", ApplicationStatus.PENDING, 2, Instant.now()
        );
    }

    @Test
    void shouldUseRequesterIdentityAndDefaultPaginationIgnoringClientRoleClaims() throws Exception {
        when(service.list("requester1", false, null, 0, 20))
            .thenReturn(new PageResponse<>(List.of(application()), 0, 20, 1, 1, true, true));

        mvc.perform(get(PATH)
                .principal(auth("requester1", "ROLE_REQUESTER"))
                .param("username", "other-requester")
                .param("canViewAll", "true"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].id").value(42))
            .andExpect(jsonPath("$.page").value(0))
            .andExpect(jsonPath("$.size").value(20))
            .andExpect(jsonPath("$.totalElements").value(1));

        verify(service).list("requester1", false, null, 0, 20);
    }

    @Test
    void shouldForwardApproverStatusFilterAndPageParameters() throws Exception {
        when(service.list("approver1", true, ApplicationStatus.PENDING, 1, 10))
            .thenReturn(new PageResponse<>(List.of(), 1, 10, 0, 0, false, true));

        mvc.perform(get(PATH)
                .principal(auth("approver1", "ROLE_APPROVER"))
                .param("status", "PENDING")
                .param("page", "1")
                .param("size", "10"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.page").value(1))
            .andExpect(jsonPath("$.size").value(10));

        verify(service).list("approver1", true, ApplicationStatus.PENDING, 1, 10);
    }

    @Test
    void shouldReturnDetailsWithDecisionHistory() throws Exception {
        var response = new InvestmentApplicationDetailsResponse(
            application(), 1,
            List.of(new DecisionResponse(
                7L, "approver1", DecisionType.APPROVE, "OK", Instant.now()
            ))
        );
        when(service.get(42L, "requester1", false)).thenReturn(response);

        mvc.perform(get(PATH + "/42").principal(auth("requester1", "ROLE_REQUESTER")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.application.id").value(42))
            .andExpect(jsonPath("$.receivedApprovals").value(1))
            .andExpect(jsonPath("$.decisions[0].decision").value("APPROVE"));

        verify(service).get(42L, "requester1", false);
    }

    @Test
    void shouldReturn404ForMissingOrInaccessibleApplication() throws Exception {
        when(service.get(42L, "requester2", false))
            .thenThrow(new ResourceNotFoundException("Investment application not found: 42"));

        mvc.perform(get(PATH + "/42").principal(auth("requester2", "ROLE_REQUESTER")))
            .andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @CsvSource({"status, UNKNOWN", "page, invalid", "size, invalid"})
    void shouldRejectInvalidQueryParameterBeforeServiceCall(String name, String value) throws Exception {
        mvc.perform(get(PATH).principal(auth("requester1", "ROLE_REQUESTER")).param(name, value))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void shouldReturn400ForUnsupportedPageSize() throws Exception {
        when(service.list("requester1", false, null, 0, 101))
            .thenThrow(new InvalidRequestException("Size must be between 1 and 100"));

        mvc.perform(get(PATH)
                .principal(auth("requester1", "ROLE_REQUESTER"))
                .param("size", "101"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void shouldRejectUnauthenticatedRequest() throws Exception {
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }
}
