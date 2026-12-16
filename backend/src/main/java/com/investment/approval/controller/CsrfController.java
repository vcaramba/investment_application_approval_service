package com.investment.approval.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Allows authenticated clients to obtain a token without disabling CSRF protection. */
@Tag(name = "Authentication")
@RestController
public class CsrfController {

    @Operation(summary = "Get a CSRF token for writes",
        description = "Execute using HTTP Basic. Copy the returned token to X-CSRF-TOKEN "
            + "on a write request, keeping the same session cookie.")
    @GetMapping("/api/v1/csrf")
    public ResponseEntity<CsrfTokenResponse> csrf(@Parameter(hidden = true) CsrfToken token) {
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(new CsrfTokenResponse(token.getHeaderName(), token.getToken()));
    }

    public record CsrfTokenResponse(String headerName, String token) {
    }
}
