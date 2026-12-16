package com.investment.approval.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.investment.approval.dto.CreateInvestmentApplicationRequest;
import com.investment.approval.dto.InvestmentApplicationResponse;
import com.investment.approval.service.InvestmentApplicationService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.security.Principal;

@Tag(name = "Investment applications")
@RestController
@RequestMapping("/api/v1/applications")
public class InvestmentApplicationController {

    private final InvestmentApplicationService applicationService;

    public InvestmentApplicationController(InvestmentApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    @Operation(summary = "Create an investment application",
        description = "Requires REQUESTER. The requester is the authenticated user. "
            + "Required approvals are calculated from the amount without currency conversion.")
    @ApiResponse(responseCode = "201", description = "Application created", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid application or category/cost center", content = @Content)
    @PostMapping
    public ResponseEntity<InvestmentApplicationResponse> create(
            @Valid @RequestBody CreateInvestmentApplicationRequest request,
            @Parameter(hidden = true) Principal principal) {
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }

        InvestmentApplicationResponse created =
            applicationService.create(request, principal.getName());

        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }
}
