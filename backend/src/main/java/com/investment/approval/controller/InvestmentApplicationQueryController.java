package com.investment.approval.controller;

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

@RestController
@RequestMapping("/api/v1/applications")
public class InvestmentApplicationQueryController {

    private final InvestmentApplicationQueryService queryService;

    public InvestmentApplicationQueryController(InvestmentApplicationQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping
    public PageResponse<InvestmentApplicationResponse> list(
            @RequestParam(name = "status", required = false) ApplicationStatus status,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size,
            Authentication authentication) {

        requireAuthenticated(authentication);
        return queryService.list(
            authentication.getName(), canViewAll(authentication), status, page, size
        );
    }

    @GetMapping("/{id}")
    public InvestmentApplicationDetailsResponse get(
            @PathVariable("id") Long applicationId,
            Authentication authentication) {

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
