package com.investment.approval.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.investment.approval.domain.ApplicationStatus;
import com.investment.approval.dto.InvestmentApplicationDetailsResponse;
import com.investment.approval.dto.InvestmentApplicationResponse;
import com.investment.approval.dto.PageResponse;
import com.investment.approval.service.InvestmentApplicationQueryService;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@Tag(name = "Investment applications")
@RestController
@RequestMapping("/api/v1/applications")
public class InvestmentApplicationQueryController {

    private final InvestmentApplicationQueryService queryService;

    public InvestmentApplicationQueryController(InvestmentApplicationQueryService queryService) {
        this.queryService = queryService;
    }

    @Operation(summary = "List investment applications",
        description = "Optional status filter. Zero-based page, size 1–100 (default 20). "
            + "Newest first. Requesters see their own applications; approvers see all.")
    @ApiResponse(responseCode = "200", description = "Page of applications", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid status or pagination", content = @Content)
    @GetMapping
    public PageResponse<InvestmentApplicationResponse> list(
            @RequestParam(name = "status", required = false) ApplicationStatus status,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size,
            @Parameter(hidden = true) Authentication authentication) {

        requireAuthenticated(authentication);
        return queryService.list(
            authentication.getName(), canViewAll(authentication), status, page, size
        );
    }

    @Operation(summary = "Get an application with decision history",
        description = "Includes received approval count and decision history. "
            + "Requesters can access their own applications; approvers can access all.")
    @ApiResponse(responseCode = "200", description = "Application details", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Application not found or outside requester scope", content = @Content)
    @GetMapping("/{id}")
    public InvestmentApplicationDetailsResponse get(
            @PathVariable("id") Long applicationId,
            @Parameter(hidden = true) Authentication authentication) {

        requireAuthenticated(authentication);
        return queryService.get(
            applicationId, authentication.getName(), canViewAll(authentication)
        );
    }

    private void requireAuthenticated(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
    }

    private boolean canViewAll(Authentication authentication) {
        return authentication.getAuthorities().stream()
            .anyMatch(authority -> "ROLE_APPROVER".equals(authority.getAuthority()));
    }
}
