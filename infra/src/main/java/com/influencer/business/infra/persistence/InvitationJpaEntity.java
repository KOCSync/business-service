package com.influencer.business.infra.persistence;

import com.influencer.business.core.domain.model.BusinessInvitation;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Entity JPA cho bảng {@code business_invitations} — tách khỏi domain
 * {@code BusinessInvitation} (core) để core không dính JPA.
 * Mapping thời gian: domain {@code Instant} (UTC) <-> entity {@code LocalDateTime}.
 */
@Entity
@Table(name = "business_invitations")
public class InvitationJpaEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "business_profile_id", nullable = false)
    private UUID businessProfileId;

    @Column(name = "koc_id", nullable = false)
    private UUID kocId;

    @Column(name = "status", nullable = false)
    private String status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public static InvitationJpaEntity from(BusinessInvitation invitation) {
        InvitationJpaEntity entity = new InvitationJpaEntity();
        entity.id = invitation.getId();
        entity.businessProfileId = invitation.getBusinessProfileId();
        entity.kocId = invitation.getKocId();
        entity.status = invitation.getStatus();
        entity.createdAt = LocalDateTime.ofInstant(invitation.getCreatedAt(), ZoneOffset.UTC);
        return entity;
    }

    public BusinessInvitation toDomain() {
        return BusinessInvitation.restore(id, businessProfileId, kocId, status,
                createdAt.toInstant(ZoneOffset.UTC));
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getBusinessProfileId() {
        return businessProfileId;
    }

    public void setBusinessProfileId(UUID businessProfileId) {
        this.businessProfileId = businessProfileId;
    }

    public UUID getKocId() {
        return kocId;
    }

    public void setKocId(UUID kocId) {
        this.kocId = kocId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
