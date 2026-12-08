package com.tinydays.backend.service.auth;

import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;

class LegalPolicyServiceTests {
    @Test void draftResourcesCannotBeEnabledByConfiguration() throws Exception {
        var policies = new LegalPolicyService(true);
        assertThat(policies.metadata().get("registrationEnabled")).isEqualTo(false);
        assertThatThrownBy(() -> policies.validate(LegalPolicyService.VERSION, LegalPolicyService.VERSION, true, true)).hasMessageContaining("503");
    }
    @Test void finalPoliciesStillRequireActivationVersionsAndBothDeclarations() {
        var pages = Map.of("privacy", "공개 방침", "terms", "공개 약관");
        var disabled = new LegalPolicyService(false, pages);
        assertThatThrownBy(() -> disabled.validate(LegalPolicyService.VERSION, LegalPolicyService.VERSION, true, true)).hasMessageContaining("503");
        var policies = new LegalPolicyService(true, pages);
        assertThatThrownBy(() -> policies.validate("old", LegalPolicyService.VERSION, true, true)).hasMessageContaining("409");
        assertThatThrownBy(() -> policies.validate(LegalPolicyService.VERSION, LegalPolicyService.VERSION, false, true)).hasMessageContaining("400");
        assertThatThrownBy(() -> policies.validate(LegalPolicyService.VERSION, LegalPolicyService.VERSION, true, false)).hasMessageContaining("400");
        policies.validate(LegalPolicyService.VERSION, LegalPolicyService.VERSION, true, true);
    }
}
