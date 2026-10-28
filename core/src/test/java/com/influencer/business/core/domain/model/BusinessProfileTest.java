package com.influencer.business.core.domain.model;

import com.influencer.business.core.domain.exception.DomainRuleViolationException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BusinessProfileTest {

    private static final Instant T1 = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant T2 = Instant.parse("2026-01-02T00:00:00Z");

    @Test
    void create_setsIdAndTimestampsAndTrimsValues() {
        BusinessProfile profile = BusinessProfile.create("  Biz Co  ", " 0123 ", null, null, T1);

        assertThat(profile.getId()).isNotNull();
        assertThat(profile.getCompanyName()).isEqualTo("Biz Co");
        assertThat(profile.getTaxCode()).isEqualTo("0123");
        assertThat(profile.getIndustry()).isNull();
        assertThat(profile.getCreatedAt()).isEqualTo(T1);
        assertThat(profile.getUpdatedAt()).isEqualTo(T1);
    }

    @Test
    void create_rejectsBlankCompanyName() {
        assertThatThrownBy(() -> BusinessProfile.create("   ", null, null, null, T1))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasMessage("companyName is required");
    }

    @Test
    void applyPatch_nullFieldsKeepOldValues_andTouchesUpdatedAt() {
        BusinessProfile profile = BusinessProfile.create("Biz Co", "0123", "retail", "HN", T1);

        profile.applyPatch(null, "0456", null, null, T2);

        assertThat(profile.getCompanyName()).isEqualTo("Biz Co");
        assertThat(profile.getTaxCode()).isEqualTo("0456");
        assertThat(profile.getIndustry()).isEqualTo("retail");
        assertThat(profile.getUpdatedAt()).isEqualTo(T2);
        assertThat(profile.getCreatedAt()).isEqualTo(T1);
    }

    @Test
    void applyPatch_blankStringClearsOptionalField() {
        BusinessProfile profile = BusinessProfile.create("Biz Co", "0123", null, null, T1);

        profile.applyPatch(null, "   ", null, null, T2);

        assertThat(profile.getTaxCode()).isNull();
        assertThat(profile.getUpdatedAt()).isEqualTo(T2);
    }

    @Test
    void applyPatch_nothingChanged_keepsUpdatedAt() {
        BusinessProfile profile = BusinessProfile.create("Biz Co", null, null, null, T1);

        profile.applyPatch(null, null, null, null, T2);

        assertThat(profile.getUpdatedAt()).isEqualTo(T1);
    }

    @Test
    void applyPatch_rejectsBlankCompanyName() {
        BusinessProfile profile = BusinessProfile.create("Biz Co", null, null, null, T1);

        assertThatThrownBy(() -> profile.applyPatch("", null, null, null, T2))
                .isInstanceOf(DomainRuleViolationException.class);
    }

    @Test
    void restore_keepsGivenId() {
        UUID id = UUID.randomUUID();
        BusinessProfile profile = BusinessProfile.restore(id, "Biz Co", null, null, null, T1, T1, 0L);

        assertThat(profile.getId()).isEqualTo(id);
        assertThat(profile.getVersion()).isEqualTo(0L);
    }
}
