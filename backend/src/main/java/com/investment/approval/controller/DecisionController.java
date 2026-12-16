package com.investment.approval.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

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

@Tag(name = "Investment applications")
@RestController
@RequestMapping("/api/v1/applications/{id}/decisions")
public class DecisionController {

    private final ApprovalService approvalService;

    public DecisionController(ApprovalService approvalService) {
        this.approvalService = approvalService;
    }

    @Operation(summary = "Approve or reject an investment application",
        description = "Requires APPROVER. A decision may include a comment. "
            + "Self-decisions, repeat decisions and decisions on finalized applications are not allowed.")
    @ApiResponse(responseCode = "201", description = "Decision recorded", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid decision", content = @Content)
    @ApiResponse(responseCode = "404", description = "Application not found", content = @Content)
    @ApiResponse(responseCode = "409", description = "Application finalized or approver already decided", content = @Content)
    @PostMapping
    public ResponseEntity<DecisionResultResponse> recordDecision(
            @PathVariable("id") Long applicationId,
            @Valid @RequestBody DecisionRequest request,
            @Parameter(hidden = true) Principal principal) {

        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }

        DecisionResultResponse result =
            approvalService.recordDecision(applicationId, request, principal.getName());

        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }
}
