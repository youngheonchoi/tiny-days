package com.tinydays.backend.service.auth;

import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;

class LegalPolicyServiceTests {
    @Test void bundledPoliciesAllowSignupWithoutActivation() throws Exception {
        var policies = new LegalPolicyService();
        assertThat(policies.metadata().get("registrationEnabled")).isEqualTo(true);
        assertThat(policies.metadata().get("draft")).isEqualTo(false);
        for (String page : new String[]{"privacy", "terms"}) {
            assertThat(policies.content(page)).contains("tiny.days.service@gmail.com", "2026년 12월 12일")
                    .doesNotContain("[확정 필요", "[공개 전 확정]", "공개 본문에 포함하지 않음");
        }
        policies.validate(LegalPolicyService.VERSION, LegalPolicyService.VERSION, true, true);
    }
    @Test void draftStatusDoesNotBlockSignup() {
        var policies = new LegalPolicyService(Map.of("privacy", "[확정 필요: 운영자]", "terms", "[공개 전 확정]"));
        assertThat(policies.metadata().get("draft")).isEqualTo(true);
        assertThat(policies.metadata().get("registrationEnabled")).isEqualTo(true);
        policies.validate(LegalPolicyService.VERSION, LegalPolicyService.VERSION, true, true);
    }
    @Test void bothDraftAndFinalPoliciesRequireCurrentVersionsAndDeclarations() {
        for (String content : new String[]{"[확정 필요]", "공개 정책"}) {
            var policies = new LegalPolicyService(Map.of("privacy", content, "terms", content));
            assertThatThrownBy(() -> policies.validate("old", LegalPolicyService.VERSION, true, true)).hasMessageContaining("409");
            assertThatThrownBy(() -> policies.validate(LegalPolicyService.VERSION, "old", true, true)).hasMessageContaining("409");
            assertThatThrownBy(() -> policies.validate(LegalPolicyService.VERSION, LegalPolicyService.VERSION, false, true)).hasMessageContaining("400");
            assertThatThrownBy(() -> policies.validate(LegalPolicyService.VERSION, LegalPolicyService.VERSION, true, false)).hasMessageContaining("400");
            policies.validate(LegalPolicyService.VERSION, LegalPolicyService.VERSION, true, true);
        }
    }
    @Test void finalPoliciesAreNotMarkedAsDraft() {
        var policies = new LegalPolicyService(Map.of("privacy", "공개 방침", "terms", "공개 약관"));
        assertThat(policies.metadata().get("draft")).isEqualTo(false);
    }
}
