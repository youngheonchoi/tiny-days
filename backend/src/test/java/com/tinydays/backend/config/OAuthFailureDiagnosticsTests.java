package com.tinydays.backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;

import static org.assertj.core.api.Assertions.assertThat;

class OAuthFailureDiagnosticsTests {
    @Test void providerDescriptionsAndUnknownCodesNeverReachLogs() {
        var known = new OAuth2AuthenticationException(new OAuth2Error("invalid_client", "secret-code-token-email", null));
        assertThat(OAuthFailureDiagnostics.reason(known)).isEqualTo("invalid_client");
        var unknown = new OAuth2AuthenticationException(new OAuth2Error("secret-code-token-email"));
        assertThat(OAuthFailureDiagnostics.reason(unknown)).isEqualTo("unclassified");
        assertThat(OAuthFailureDiagnostics.reason(new IllegalStateException("secret-code-token-email")))
                .isEqualTo("unclassified");
    }

    @Test void nestedFailuresAndMissingSessionCanBeDiagnosedWithoutIdentifiers() {
        var nested = new RuntimeException("private", new OAuth2AuthenticationException(new OAuth2Error("authorization_request_not_found")));
        assertThat(OAuthFailureDiagnostics.reason(nested)).isEqualTo("authorization_request_not_found");
        assertThat(OAuthFailureDiagnostics.reason(null)).isEqualTo("unclassified");
    }
}
