package com.influencer.business.infra.persistence.entity;

import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Outbox cho su kien duyet/tu choi ho so doanh nghiep (bước 10:
 * topic business.profile.reviewed). Ghi CUNG TRANSACTION voi thay doi
 * trang thai review; publisher @Scheduled gui Kafka thanh cong (get)
 * moi danh dau published. Loi giua lo → dung lo, khong danh dau.
 */
@Entity
@Table(name = "business_profile_review_outbox")
@EntityListeners(AuditingEntityListener.class)
public class BusinessProfileReviewOutboxJpaEntity {

    // ----- 4 cột audit (Spring Data JPA auditing, JpaAuditingConfig) -----
    @CreatedDate
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
    @CreatedBy
    @Column(name = "created_by", updatable = false)
    private UUID createdBy;
    @LastModifiedDate
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
    @LastModifiedBy
    @Column(name = "updated_by")
    private UUID updatedBy;

    @Id @Column(name = "event_id") private UUID eventId;
    @Column(name = "business_id", nullable = false) private UUID businessId;
    @Column(nullable = false, columnDefinition = "varchar(16)") private String decision;
    @Column(nullable = false, columnDefinition = "text") private String payload;
    @Column(name = "occurred_at", nullable = false) private LocalDateTime occurredAt;
    @Column(name = "published_at") private LocalDateTime publishedAt;
    @Column(nullable = false) private int attempts;

    protected BusinessProfileReviewOutboxJpaEntity() { }

    public static BusinessProfileReviewOutboxJpaEntity of(UUID eventId, UUID businessId,
                                                          String decision, String payload,
                                                          Instant at) {
        BusinessProfileReviewOutboxJpaEntity event = new BusinessProfileReviewOutboxJpaEntity();
        event.eventId = eventId;
        event.businessId = businessId;
        event.decision = decision;
        event.payload = payload;
        event.occurredAt = LocalDateTime.ofInstant(at, ZoneOffset.UTC);
        return event;
    }

    public UUID getEventId() { return eventId; }
    public UUID getBusinessId() { return businessId; }
    public String getPayload() { return payload; }
    public void markAttempt() { attempts++; }
    public void markPublished(Instant at) { publishedAt = LocalDateTime.ofInstant(at, ZoneOffset.UTC); }
}
