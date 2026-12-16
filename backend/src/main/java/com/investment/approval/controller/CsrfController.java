package com.investment.approval.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Allows authenticated clients to obtain a token without disabling CSRF protection. */
@RestController
public class CsrfController {

    @GetMapping("/api/v1/csrf")
    public ResponseEntity<CsrfTokenResponse> csrf(CsrfToken token) {
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(new CsrfTokenResponse(token.getHeaderName(), token.getToken()));
    }

    public record CsrfTokenResponse(String headerName, String token) {
    }
}
