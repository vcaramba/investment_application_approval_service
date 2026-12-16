package com.investment.approval.controller;

import com.investment.approval.dto.DecisionRequest;
import com.investment.approval.dto.DecisionResultResponse;
import com.investment.approval.service.ApprovalService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.security.Principal;

@RestController
@RequestMapping("/api/v1/applications/{id}/decisions")
public class DecisionController {

    private final ApprovalService approvalService;

    public DecisionController(ApprovalService approvalService) {
        this.approvalService = approvalService;
    }

    @PostMapping
    public ResponseEntity<DecisionResultResponse> recordDecision(
            @PathVariable("id") Long applicationId,
            @Valid @RequestBody DecisionRequest request,
            Principal principal) {

        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }

        DecisionResultResponse result =
            approvalService.recordDecision(applicationId, request, principal.getName());

        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }
}
