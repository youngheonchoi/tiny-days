package com.tinydays.backend.config;

import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;

import java.util.Set;

/** Only fixed categories may enter the journal; never provider descriptions or exceptions. */
final class OAuthFailureDiagnostics {
    private static final Set<String> CODES = Set.of(
            "invalid_client", "invalid_grant", "access_denied", "invalid_request",
            "invalid_scope", "unauthorized_client", "server_error", "temporarily_unavailable",
            "authorization_request_not_found", "invalid_state_parameter", "invalid_token_response",
            "invalid_id_token", "invalid_user_info_response", "missing_user_info_uri",
            "invalid_nonce");

    private OAuthFailureDiagnostics() {}

    static String reason(Throwable failure) {
        for (int depth = 0; failure != null && depth < 10; depth++, failure = failure.getCause()) {
            String code = null;
            if (failure instanceof OAuth2AuthenticationException oauth) code = oauth.getError().getErrorCode();
            if (failure instanceof OAuth2AuthorizationException oauth) code = oauth.getError().getErrorCode();
            if (CODES.contains(code == null ? "" : code)) return code;
        }
        return "unclassified";
    }
}
