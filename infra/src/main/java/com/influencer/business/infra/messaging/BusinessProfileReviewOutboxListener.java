package com.influencer.business.infra.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.influencer.business.core.domain.event.BusinessProfileApprovedEvent;
import com.influencer.business.core.domain.event.BusinessProfileRejectedEvent;
import com.influencer.business.infra.persistence.entity.BusinessProfileReviewOutboxJpaEntity;
import com.influencer.business.infra.persistence.repository.BusinessProfileReviewOutboxJpaRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Bước 10 — ghi su kien review ho so vao transactional outbox truoc khi
 * commit (BEFORE_COMMIT van con transaction, nen insertoutbox cung
 * commit/rollback voi thay doi trang thai). Sau do publisher @Scheduled
 * gui Kafka topic business.profile.reviewed (key = businessId).
 *
 * Khac voi BusinessReviewNotificationListener (AFTER_COMMIT, goi REST):
 * REST la duong chinh hien tai; Kafka la duong moi, consumer notification
 * chua bat mac dinh (PROFILE_REVIEW_KAFKA_ENABLED=false) nen khong co
 * email phat sinh tu Kafka cho toi khi cat chuyen.
 */
@Component
public class BusinessProfileReviewOutboxListener {
    private final BusinessProfileReviewOutboxJpaRepository repository;
    private final ObjectMapper mapper;

    public BusinessProfileReviewOutboxListener(BusinessProfileReviewOutboxJpaRepository repository,
                                               ObjectMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void onApproved(BusinessProfileApprovedEvent event) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("businessId", event.businessId().toString());
        payload.put("decision", "APPROVED");
        payload.put("companyName", event.companyName());
        payload.put("ownerUserId", event.ownerUserId() == null ? null : event.ownerUserId().toString());
        payload.put("ownerEmail", event.ownerEmail());
        payload.put("adminId", event.adminId().toString());
        payload.put("reviewedAt", event.reviewedAt().toString());
        save(event.businessId(), payload, event.reviewedAt());
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void onRejected(BusinessProfileRejectedEvent event) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("businessId", event.businessId().toString());
        payload.put("decision", "REJECTED");
        payload.put("companyName", event.companyName());
        payload.put("ownerUserId", event.ownerUserId() == null ? null : event.ownerUserId().toString());
        payload.put("ownerEmail", event.ownerEmail());
        payload.put("reason", event.reason());
        payload.put("adminId", event.adminId().toString());
        payload.put("reviewedAt", event.reviewedAt().toString());
        save(event.businessId(), payload, event.reviewedAt());
    }

    private void save(java.util.UUID businessId, Map<String, Object> payload, java.time.Instant at) {
        UUID eventId = UUID.randomUUID();
        payload.put("eventId", eventId.toString());
        try {
            String json = mapper.writeValueAsString(payload);
            repository.save(BusinessProfileReviewOutboxJpaEntity.of(
                    eventId, businessId, (String) payload.get("decision"), json, at));
        } catch (Exception e) {
            // BEFORE_COMMIT phai fail-closed: review va outbox cung commit hoac cung rollback.
            throw new IllegalStateException(
                    "Khong the ghi business_profile_review_outbox cho business " + businessId, e);
        }
    }
}
