package com.influencer.business.infra.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Outbox cho event {@code upload.file-replaced} (giấy chứng nhận đổi file → upload-service xoá file cũ).
 * Ghi CÙNG TRANSACTION với việc ghi đè file_id; publisher @Scheduled gửi Kafka thành công (get) mới
 * đánh dấu published.
 */
@Entity
@Table(name = "business_file_replaced_outbox")
@EntityListeners(AuditingEntityListener.class)
public class FileReplacedOutboxJpaEntity {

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
    @Column(name = "entity_id", nullable = false) private UUID entityId;
    @Column(nullable = false, columnDefinition = "text") private String payload;
    @Column(name = "occurred_at", nullable = false) private LocalDateTime occurredAt;
    @Column(name = "published_at") private LocalDateTime publishedAt;
    @Column(nullable = false) private int attempts;

    protected FileReplacedOutboxJpaEntity() { }

    public static FileReplacedOutboxJpaEntity of(UUID eventId, UUID entityId, String payload, Instant at) {
        FileReplacedOutboxJpaEntity event = new FileReplacedOutboxJpaEntity();
        event.eventId = eventId;
        event.entityId = entityId;
        event.payload = payload;
        event.occurredAt = LocalDateTime.ofInstant(at, ZoneOffset.UTC);
        return event;
    }

    public UUID getEventId() { return eventId; }
    public UUID getEntityId() { return entityId; }
    public String getPayload() { return payload; }
    public LocalDateTime getPublishedAt() { return publishedAt; }
    public int getAttempts() { return attempts; }
    public void markAttempt() { attempts++; }
    public void markPublished(Instant at) { publishedAt = LocalDateTime.ofInstant(at, ZoneOffset.UTC); }
}
