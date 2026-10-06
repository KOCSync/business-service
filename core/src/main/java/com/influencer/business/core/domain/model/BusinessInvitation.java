package com.influencer.business.core.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Lời mời KOC của doanh nghiệp — gate BR-0.1: chỉ tạo được khi
 * {@code kycStatus=APPROVED} (kiểm tra trong InvitationService).
 */
public class BusinessInvitation {

    private final UUID id;
    private final UUID businessProfileId;
    private final UUID kocId;
    private final String status;
    private final Instant createdAt;

    private BusinessInvitation(UUID id, UUID businessProfileId, UUID kocId,
                               String status, Instant createdAt) {
        this.id = id;
        this.businessProfileId = businessProfileId;
        this.kocId = kocId;
        this.status = status;
        this.createdAt = createdAt;
    }

    public static BusinessInvitation create(UUID businessProfileId, UUID kocId, Instant now) {
        return new BusinessInvitation(UUID.randomUUID(), businessProfileId, kocId, "INVITED", now);
    }

    /** Dựng lại từ DB (PersistenceAdapter). */
    public static BusinessInvitation restore(UUID id, UUID businessProfileId, UUID kocId,
                                             String status, Instant createdAt) {
        return new BusinessInvitation(id, businessProfileId, kocId, status, createdAt);
    }

    public UUID getId() {
        return id;
    }

    public UUID getBusinessProfileId() {
        return businessProfileId;
    }

    public UUID getKocId() {
        return kocId;
    }

    public String getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
