package com.investment.approval.controller;

import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CurrentUserController {

    @GetMapping("/api/v1/me")
    public ResponseEntity<CurrentUserResponse> me(Authentication authentication) {
        List<String> roles = authentication.getAuthorities().stream()
            .map(GrantedAuthority::getAuthority)
            .filter(authority -> authority.startsWith("ROLE_"))
            .map(authority -> authority.substring("ROLE_".length()))
            .sorted()
            .toList();

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(new CurrentUserResponse(authentication.getName(), roles));
    }

    public record CurrentUserResponse(String username, List<String> roles) {
    }
}
