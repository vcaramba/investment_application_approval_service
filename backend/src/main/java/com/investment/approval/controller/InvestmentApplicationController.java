package com.investment.approval.controller;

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

@RestController
@RequestMapping("/api/v1/applications")
public class InvestmentApplicationController {

    private final InvestmentApplicationService applicationService;

    public InvestmentApplicationController(InvestmentApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    @PostMapping
    public ResponseEntity<InvestmentApplicationResponse> create(
            @Valid @RequestBody CreateInvestmentApplicationRequest request,
            Principal principal) {
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }

        InvestmentApplicationResponse created =
            applicationService.create(request, principal.getName());

        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }
}
