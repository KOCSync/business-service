package com.influencer.business.api.web;

import com.influencer.business.api.security.BusinessInternalProperties;
import com.influencer.business.core.application.port.in.Actor;
import com.influencer.business.core.application.port.in.GetBusinessProfileQuery;
import com.influencer.business.core.domain.exception.OperationNotPermittedException;
import com.influencer.business.core.domain.model.BusinessProfile;
import com.influencer.business.core.domain.model.BusinessReviewStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InternalBusinessControllerTest {

    private static final String SECRET = "business-secret-123";
    private final BusinessProfile profile = BusinessProfile.restore(
            UUID.randomUUID(), "BSN000001", "Biz", null, null, null, BusinessReviewStatus.APPROVED,
            null, null, null, Instant.EPOCH, Instant.EPOCH, 0L);
    private final InternalBusinessController controller = new InternalBusinessController(
            new StubQuery(profile), new BusinessInternalProperties(SECRET));

    @Test
    void getReviewStatus_withValidSecret_returnsStatus() {
        var response = controller.getReviewStatus(profile.getId(), SECRET);

        assertThat(response.businessId()).isEqualTo(profile.getId());
        assertThat(response.reviewStatus()).isEqualTo(BusinessReviewStatus.APPROVED);
    }

    @Test
    void getReviewStatus_withMissingOrWrongSecret_isRejected() {
        assertThatThrownBy(() -> controller.getReviewStatus(profile.getId(), null))
                .isInstanceOf(OperationNotPermittedException.class);
        assertThatThrownBy(() -> controller.getReviewStatus(profile.getId(), "wrong"))
                .isInstanceOf(OperationNotPermittedException.class);
    }

    @Test
    void properties_rejectShortSecret() {
        assertThatThrownBy(() -> new BusinessInternalProperties("too-short"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private record StubQuery(BusinessProfile profile) implements GetBusinessProfileQuery {
        @Override public BusinessProfile getById(UUID id) { return profile; }
        @Override public BusinessProfile getByCode(String code) { return profile; }
        @Override public List<BusinessProfile> getAll() { return List.of(profile); }
        @Override public BusinessProfile getMine(Actor actor) { return profile; }
    }
}
