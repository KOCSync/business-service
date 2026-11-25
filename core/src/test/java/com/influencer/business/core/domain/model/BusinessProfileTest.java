package com.influencer.business.core.domain.model;

import com.influencer.business.core.domain.exception.DomainRuleViolationException;
import com.influencer.business.core.domain.exception.ReviewStateConflictException;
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
        assertThat(profile.getReviewStatus()).isEqualTo(BusinessReviewStatus.PENDING);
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

        profile.applyAdminPatch(null, "0456", null, null, T2);

        assertThat(profile.getCompanyName()).isEqualTo("Biz Co");
        assertThat(profile.getTaxCode()).isEqualTo("0456");
        assertThat(profile.getIndustry()).isEqualTo("retail");
        assertThat(profile.getUpdatedAt()).isEqualTo(T2);
        assertThat(profile.getCreatedAt()).isEqualTo(T1);
    }

    @Test
    void applyPatch_blankStringClearsOptionalField() {
        BusinessProfile profile = BusinessProfile.create("Biz Co", "0123", null, null, T1);

        profile.applyAdminPatch(null, "   ", null, null, T2);

        assertThat(profile.getTaxCode()).isNull();
        assertThat(profile.getUpdatedAt()).isEqualTo(T2);
    }

    @Test
    void applyPatch_nothingChanged_keepsUpdatedAt() {
        BusinessProfile profile = BusinessProfile.create("Biz Co", null, null, null, T1);

        profile.applyAdminPatch(null, null, null, null, T2);

        assertThat(profile.getUpdatedAt()).isEqualTo(T1);
    }

    @Test
    void applyPatch_rejectsBlankCompanyName() {
        BusinessProfile profile = BusinessProfile.create("Biz Co", null, null, null, T1);

        assertThatThrownBy(() -> profile.applyAdminPatch("", null, null, null, T2))
                .isInstanceOf(DomainRuleViolationException.class);
    }

    @Test
    void restore_keepsGivenId() {
        UUID id = UUID.randomUUID();
        BusinessProfile profile = BusinessProfile.restore(id, "BSN000001", "Biz Co", null, null, null,
                BusinessReviewStatus.APPROVED, null, null, null, T1, T1, 0L);

        assertThat(profile.getId()).isEqualTo(id);
        assertThat(profile.getVersion()).isEqualTo(0L);
    }

    @Test
    void reject_thenAdminEditsAndSubmits_clearsReviewMetadata() {
        BusinessProfile profile = BusinessProfile.create("Biz Co", null, null, null, T1);
        UUID adminId = UUID.randomUUID();

        profile.reject(adminId, "  Thiáº¿u Ä‘á»‹a chá»‰  ", T2);

        assertThat(profile.getReviewStatus()).isEqualTo(BusinessReviewStatus.REJECTED);
        assertThat(profile.getRejectionReason()).isEqualTo("Thiáº¿u Ä‘á»‹a chá»‰");
        assertThat(profile.getReviewedBy()).isEqualTo(adminId);
        assertThat(profile.getReviewedAt()).isEqualTo(T2);

        profile.applyAdminPatch(null, null, null, "HÃ  Ná»™i", T2.plusSeconds(1));
        profile.submitForReview(T2.plusSeconds(2));

        assertThat(profile.getReviewStatus()).isEqualTo(BusinessReviewStatus.PENDING);
        assertThat(profile.getRejectionReason()).isNull();
        assertThat(profile.getReviewedBy()).isNull();
        assertThat(profile.getReviewedAt()).isNull();
    }

    @Test
    void approveAndReject_onlyAcceptPending() {
        BusinessProfile approved = BusinessProfile.create("A", null, null, null, T1);
        approved.approve(UUID.randomUUID(), T2);

        assertThatThrownBy(() -> approved.approve(UUID.randomUUID(), T2))
                .isInstanceOf(ReviewStateConflictException.class);

        BusinessProfile rejected = BusinessProfile.create("B", null, null, null, T1);
        rejected.reject(UUID.randomUUID(), "invalid", T2);

        assertThatThrownBy(() -> rejected.reject(UUID.randomUUID(), "again", T2))
                .isInstanceOf(ReviewStateConflictException.class);
    }

    @Test
    void submit_onlyAcceptsRejected() {
        BusinessProfile pending = BusinessProfile.create("A", null, null, null, T1);
        assertThatThrownBy(() -> pending.submitForReview(T2))
                .isInstanceOf(ReviewStateConflictException.class);

        BusinessProfile approved = BusinessProfile.create("B", null, null, null, T1);
        approved.approve(UUID.randomUUID(), T2);
        assertThatThrownBy(() -> approved.submitForReview(T2.plusSeconds(1)))
                .isInstanceOf(ReviewStateConflictException.class);
    }

    @Test
    void reject_requiresReasonWithAtMost500Characters() {
        BusinessProfile missingReason = BusinessProfile.create("A", null, null, null, T1);
        assertThatThrownBy(() -> missingReason.reject(UUID.randomUUID(), "  ", T2))
                .isInstanceOf(DomainRuleViolationException.class);

        BusinessProfile longReason = BusinessProfile.create("B", null, null, null, T1);
        assertThatThrownBy(() -> longReason.reject(UUID.randomUUID(), "x".repeat(501), T2))
                .isInstanceOf(DomainRuleViolationException.class);
    }
}

