package com.influencer.business.infra.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.influencer.business.core.domain.event.BusinessProfileApprovedEvent;
import com.influencer.business.core.domain.event.BusinessProfileRejectedEvent;
import com.influencer.business.infra.persistence.entity.BusinessProfileReviewOutboxJpaEntity;
import com.influencer.business.infra.persistence.repository.BusinessProfileReviewOutboxJpaRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * Outbox ghi cung transaction voi thay doi trang thai review:
 * payload JSON phai escape dung companyName/reason va giu du event data.
 */
class BusinessProfileReviewOutboxListenerTest {

    private final BusinessProfileReviewOutboxJpaRepository repository =
            mock(BusinessProfileReviewOutboxJpaRepository.class);
    private final ObjectMapper mapper = new ObjectMapper();
    private final BusinessProfileReviewOutboxListener listener =
            new BusinessProfileReviewOutboxListener(repository, mapper);

    @Test
    void duyetHoSo_ghiOutboxPayloadDung() throws Exception {
        UUID businessId = UUID.randomUUID();
        Instant reviewedAt = Instant.parse("2026-11-04T10:00:00Z");

        listener.onApproved(new BusinessProfileApprovedEvent(
                businessId, "Công ty TNHH \"ABC\"", UUID.randomUUID(),
                "owner@example.com", UUID.randomUUID(), reviewedAt));

        ArgumentCaptor<BusinessProfileReviewOutboxJpaEntity> captor =
                ArgumentCaptor.forClass(BusinessProfileReviewOutboxJpaEntity.class);
        verify(repository).save(captor.capture());
        BusinessProfileReviewOutboxJpaEntity saved = captor.getValue();
        assertThat(saved.getBusinessId()).isEqualTo(businessId);
        assertThat(saved.getPayload())
                .contains("\"decision\":\"APPROVED\"")
                .contains("Công ty TNHH \\\"ABC\\\"")
                .contains("\"reviewedAt\":\"2026-11-04T10:00:00Z\"");
        JsonNode payload = mapper.readTree(saved.getPayload());
        assertThat(payload.path("eventId").asText()).isEqualTo(saved.getEventId().toString());
    }

    @Test
    void tuChoiHoSo_ghiOutboxCoReason() {
        UUID businessId = UUID.randomUUID();

        listener.onRejected(new BusinessProfileRejectedEvent(
                businessId, "Công ty ABC", UUID.randomUUID(), "owner@example.com",
                "Thiếu giấy phép\nkinh doanh", UUID.randomUUID(), Instant.now()));

        ArgumentCaptor<BusinessProfileReviewOutboxJpaEntity> captor =
                ArgumentCaptor.forClass(BusinessProfileReviewOutboxJpaEntity.class);
        verify(repository).save(captor.capture());
        BusinessProfileReviewOutboxJpaEntity saved = captor.getValue();
        assertThat(saved.getPayload())
                .contains("\"decision\":\"REJECTED\"")
                .contains("Thiếu giấy phép\\nkinh doanh");
    }

    @Test
    void ownerNull_vanGhiOutbox_consumerSeTuXuLy() {
        UUID businessId = UUID.randomUUID();

        listener.onApproved(new BusinessProfileApprovedEvent(
                businessId, "Ho so cu", null, null, UUID.randomUUID(), Instant.now()));

        ArgumentCaptor<BusinessProfileReviewOutboxJpaEntity> captor =
                ArgumentCaptor.forClass(BusinessProfileReviewOutboxJpaEntity.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getPayload()).contains("\"ownerUserId\":null");
        assertThat(captor.getValue().getPayload()).contains("\"ownerEmail\":null");
    }

    @Test
    void ghiOutboxLoi_phaiLanRaDeRollbackReview() {
        doThrow(new RuntimeException("database unavailable"))
                .when(repository).save(any(BusinessProfileReviewOutboxJpaEntity.class));

        assertThatThrownBy(() -> listener.onApproved(new BusinessProfileApprovedEvent(
                UUID.randomUUID(), "Cong ty ABC", UUID.randomUUID(), "owner@example.com",
                UUID.randomUUID(), Instant.now())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("business_profile_review_outbox")
                .hasRootCauseMessage("database unavailable");
    }
}
