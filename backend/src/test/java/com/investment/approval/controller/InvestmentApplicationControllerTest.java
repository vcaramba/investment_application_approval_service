package com.investment.approval.controller;

import com.investment.approval.domain.ApplicationStatus;
import com.investment.approval.dto.CategoryResponse;
import com.investment.approval.dto.CostCenterResponse;
import com.investment.approval.dto.CreateInvestmentApplicationRequest;
import com.investment.approval.dto.InvestmentApplicationResponse;
import com.investment.approval.exception.GlobalExceptionHandler;
import com.investment.approval.exception.InvalidRequestException;
import com.investment.approval.service.InvestmentApplicationService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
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

class InvestmentApplicationControllerTest {

    private static final String VALID_JSON = """
        {
          "title": "New laptops",
          "description": "Replacement",
          "amount": 1000.01,
          "currency": "EUR",
          "categoryId": 1,
          "costCenterId": 2
        }
        """;

    private InvestmentApplicationService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(InvestmentApplicationService.class);
        mvc = MockMvcBuilders
            .standaloneSetup(new InvestmentApplicationController(service))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    }

    @Test
    void shouldReturnCreatedAndUseAuthenticatedPrincipal() throws Exception {
        var created = new InvestmentApplicationResponse(
            42L, "New laptops", "Replacement", new BigDecimal("1000.01"), "EUR",
            new CategoryResponse(1L, "IT"),
            new CostCenterResponse(2L, "Hardware", 1L),
            "requester1", ApplicationStatus.PENDING, 2, Instant.now()
        );

        when(service.create(any(CreateInvestmentApplicationRequest.class), eq("requester1")))
            .thenReturn(created);

        mvc.perform(post("/api/v1/applications")
                .principal(() -> "requester1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_JSON))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(42))
            .andExpect(jsonPath("$.status").value("PENDING"))
            .andExpect(jsonPath("$.requiredApprovals").value(2))
            .andExpect(jsonPath("$.requester").value("requester1"));

        verify(service).create(any(CreateInvestmentApplicationRequest.class), eq("requester1"));
    }

    @Test
    void shouldRejectInvalidRequestBeforeCallingService() throws Exception {
        mvc.perform(post("/api/v1/applications")
                .principal(() -> "requester1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_JSON.replace("1000.01", "0")))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors[0].field").value("amount"));

        verifyNoInteractions(service);
    }

    @Test
    void shouldReturnBadRequestForInvalidCategoryCostCenterPair() throws Exception {
        when(service.create(any(CreateInvestmentApplicationRequest.class), eq("requester1")))
            .thenThrow(new InvalidRequestException("Invalid category and cost center"));

        mvc.perform(post("/api/v1/applications")
                .principal(() -> "requester1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_JSON))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.detail").value("Invalid category and cost center"));
    }

    @Test
    void shouldRejectMalformedJson() throws Exception {
        mvc.perform(post("/api/v1/applications")
                .principal(() -> "requester1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{"))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }
}
