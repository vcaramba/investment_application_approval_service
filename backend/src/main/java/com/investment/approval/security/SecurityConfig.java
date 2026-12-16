package com.investment.approval.security;

import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http, AuthenticationManager authenticationManager) throws Exception {
        http
            .authenticationManager(authenticationManager)
            .httpBasic(Customizer.withDefaults())
            .formLogin(AbstractHttpConfigurer::disable)
            .logout(AbstractHttpConfigurer::disable)
            .requestCache(AbstractHttpConfigurer::disable)
            // Authenticate every request; do not persist Authentication in a session.
            .securityContext(context -> context
                .securityContextRepository(new RequestAttributeSecurityContextRepository()))
            // A session can still be created for the CSRF token.
            .sessionManagement(session -> session
                .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
            .csrf(csrf -> csrf
                .csrfTokenRepository(new HttpSessionCsrfTokenRepository()))
            .authorizeHttpRequests(auth -> auth
                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                // Only documentation metadata and static UI assets are public.
                .requestMatchers(HttpMethod.GET,
                    "/swagger-ui.html", "/swagger-ui/**",
                    "/v3/api-docs", "/v3/api-docs/**", "/v3/api-docs.yaml").permitAll()
                .requestMatchers(HttpMethod.GET,
                    "/actuator/health", "/actuator/health/**").permitAll()
                .requestMatchers(HttpMethod.GET,
                    "/api/v1/me",
                    "/api/v1/csrf",
                    "/api/v1/categories",
                    "/api/v1/categories/*/cost-centers",
                    "/api/v1/applications",
                    "/api/v1/applications/*").hasAnyRole("REQUESTER", "APPROVER")
                .requestMatchers(HttpMethod.POST,
                    "/api/v1/applications").hasRole("REQUESTER")
                .requestMatchers(HttpMethod.POST,
                    "/api/v1/applications/*/decisions").hasRole("APPROVER")
                .requestMatchers(HttpMethod.GET,
                    "/actuator/metrics", "/actuator/metrics/**").hasRole("APPROVER")
                .anyRequest().denyAll());
        return http.build();
    }
}
