package com.tinydays.backend.config;

import com.tinydays.backend.security.ClientSessionFilter;
import com.tinydays.backend.service.auth.ClientAccountService;
import com.tinydays.backend.service.auth.DesktopLoginService;
import org.springframework.context.annotation.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.*;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.oauth2.client.registration.*;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.cors.*;

import java.util.*;

@Configuration
public class ClientSecurityConfig {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(ClientSecurityConfig.class);
    public static final String ATTEMPT = "tinyDaysLoginAttempt";

    @Bean
    ClientRegistrationRepository googleRegistration(@Value("${app.google.client-id}") String id, @Value("${app.google.client-secret:}") String secret, @Value("${app.google.redirect-uri}") String redirect) {
        return new InMemoryClientRegistrationRepository(CommonOAuth2Provider.GOOGLE.getBuilder("google").clientId(id).clientSecret(secret.isBlank() ? "not-configured" : secret).redirectUri(redirect).scope("openid", "email", "profile").build());
    }

    @Bean
    @Order(1)
    SecurityFilterChain clientSecurity(HttpSecurity http, ClientAccountService accounts, @Value("${app.client.origins}") String origins) throws Exception {
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(Arrays.stream(origins.split(",")).map(String::strip).toList());
        cors.setAllowedMethods(List.of("GET", "POST", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Content-Type", "Authorization"));
        cors.setMaxAge(3600L);
        cors.addAllowedOrigin("tiny-days://app");
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/client/**", cors);
        return http.securityMatcher("/api/client/**").cors(c -> c.configurationSource(source)).csrf(c -> c.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a.requestMatchers(org.springframework.http.HttpMethod.GET, "/api/client/posts", "/api/client/posts/*", "/api/client/policies").permitAll().requestMatchers("/api/client/weather", "/api/client/login-attempts", "/api/client/login-attempts/*/exchange", "/api/client/login-attempts/*/register", "/api/client/login-attempts/*/cancel").permitAll().anyRequest().hasRole("MEMBER"))
                .exceptionHandling(e -> e.authenticationEntryPoint((req, res, ex) -> res.setStatus(401)))
                .addFilterBefore(new ClientSessionFilter(accounts), UsernamePasswordAuthenticationFilter.class).build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain googleSecurity(HttpSecurity http, DesktopLoginService login, ClientAccountService accounts) throws Exception {
        return http.securityMatcher("/auth/**", "/oauth2/**", "/login/oauth2/**")
                .authorizeHttpRequests(a -> a.anyRequest().permitAll())
                .oauth2Login(o -> o.loginPage("/auth/result").successHandler((req, res, auth) -> {
                    var session = req.getSession(false);
                    var id = session == null ? null : (UUID) session.getAttribute(ATTEMPT);
                    try {
                        if (id == null || !(auth.getPrincipal() instanceof OidcUser user))
                            throw new IllegalArgumentException();
                        login.completeGoogle(id, user);
                        res.sendRedirect(req.getContextPath() + "/auth/result?success");
                    } catch (RuntimeException exception) {
                        LOG.warn("Google login failed: stage=account_handoff reason={} session_present={} attempt_present={}",
                                OAuthFailureDiagnostics.reason(exception), session != null, id != null);
                        if (id != null) login.fail(id);
                        res.sendRedirect(req.getContextPath() + "/auth/result?error");
                    } finally {
                        if (session != null) session.invalidate();
                        org.springframework.security.core.context.SecurityContextHolder.clearContext();
                    }
                }).failureHandler((req, res, ex) -> {
                    var session = req.getSession(false);
                    LOG.warn("Google login failed: stage=oauth_callback reason={} session_present={} attempt_present={}",
                            OAuthFailureDiagnostics.reason(ex), session != null,
                            session != null && session.getAttribute(ATTEMPT) instanceof UUID);
                    if (session != null) {
                        Object id = session.getAttribute(ATTEMPT);
                        if (id instanceof UUID uuid) login.fail(uuid);
                        session.invalidate();
                    }
                    res.sendRedirect(req.getContextPath() + "/auth/result?error");
                })).build();
    }
}
