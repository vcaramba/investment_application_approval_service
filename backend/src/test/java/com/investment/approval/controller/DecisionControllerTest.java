package com.investment.approval.controller;

import com.investment.approval.domain.ApplicationStatus;
import com.investment.approval.domain.DecisionType;
import com.investment.approval.dto.DecisionRequest;
import com.investment.approval.dto.DecisionResponse;
import com.investment.approval.dto.DecisionResultResponse;
import com.investment.approval.exception.DecisionConflictException;
import com.investment.approval.exception.ForbiddenOperationException;
import com.investment.approval.exception.GlobalExceptionHandler;
import com.investment.approval.exception.ResourceNotFoundException;
import com.investment.approval.service.ApprovalService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DecisionControllerTest {

    private static final String PATH = "/api/v1/applications/42/decisions";
    private ApprovalService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(ApprovalService.class);
        mvc = MockMvcBuilders.standaloneSetup(new DecisionController(service))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    }

    @Test
    void shouldRecordDecisionUsingAuthenticatedPrincipal() throws Exception {
        DecisionRequest request = new DecisionRequest(DecisionType.APPROVE, "OK");
        var response = new DecisionResultResponse(
            42L, ApplicationStatus.PENDING, 2, 1,
            new DecisionResponse(7L, "approver1", DecisionType.APPROVE, "OK", Instant.now())
        );

        when(service.recordDecision(42L, request, "approver1")).thenReturn(response);

        mvc.perform(post(PATH)
                .principal(() -> "approver1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"APPROVE\",\"comment\":\"OK\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.applicationId").value(42))
            .andExpect(jsonPath("$.status").value("PENDING"))
            .andExpect(jsonPath("$.receivedApprovals").value(1))
            .andExpect(jsonPath("$.decision.approver").value("approver1"));

        verify(service).recordDecision(42L, request, "approver1");
    }

    @Test
    void shouldRejectMissingDecisionBeforeCallingService() throws Exception {
        mvc.perform(post(PATH)
                .principal(() -> "approver1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void shouldRejectUnknownDecisionBeforeCallingService() throws Exception {
        mvc.perform(post(PATH)
                .principal(() -> "approver1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"MAYBE\"}"))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void shouldRejectExcessivelyLongComment() throws Exception {
        mvc.perform(post(PATH)
                .principal(() -> "approver1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"REJECT\",\"comment\":\"" + "a".repeat(2001) + "\"}"))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void shouldRejectMissingPrincipal() throws Exception {
        mvc.perform(post(PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"APPROVE\"}"))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @CsvSource({"missing, 404", "conflict, 409", "forbidden, 403"})
    void shouldMapBusinessExceptionsToHttpStatus(String kind, int expectedStatus) throws Exception {
        RuntimeException exception = switch (kind) {
            case "missing" -> new ResourceNotFoundException("Application not found");
            case "conflict" -> new DecisionConflictException("Application already closed");
            case "forbidden" -> new ForbiddenOperationException("Self-decision is forbidden");
            default -> throw new IllegalArgumentException(kind);
        };

        when(service.recordDecision(eq(42L), any(DecisionRequest.class), eq("approver1")))
            .thenThrow(exception);

        mvc.perform(post(PATH)
                .principal(() -> "approver1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"APPROVE\"}"))
            .andExpect(status().is(expectedStatus))
            .andExpect(jsonPath("$.detail").value(exception.getMessage()));
    }
}
