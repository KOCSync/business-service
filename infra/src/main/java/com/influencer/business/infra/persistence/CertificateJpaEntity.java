package com.influencer.business.infra.persistence;

import com.influencer.business.core.domain.model.BusinessCertificate;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Entity JPA riêng cho bảng {@code business_certificates} — tách khỏi domain
 * {@code BusinessCertificate} (core) để core không dính JPA.
 *
 * <p>{@code file_data bytea} lưu nguyên file (tối đa 5MB — guard trong core).
 * Mapping thời gian: domain Instant (UTC) ↔ LocalDateTime (timestamp without tz).</p>
 */
@Entity
@Table(name = "business_certificates")
public class CertificateJpaEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "business_profile_id", nullable = false)
    private UUID businessProfileId;

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    @Column(name = "file_type", nullable = false, length = 100)
    private String fileType;

    // Khong dung @Lob: Hibernate + PostgreSQL se map sang OID (bigint) ->
    // loi "bytea but expression is of type bigint". byte[] thuong = bytea.
    @Column(name = "file_data", nullable = false, columnDefinition = "bytea")
    private byte[] fileData;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "submitted_at", nullable = false, updatable = false)
    private LocalDateTime submittedAt;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @Column(name = "review_notes", columnDefinition = "text")
    private String reviewNotes;

    protected CertificateJpaEntity() {
    }

    public static CertificateJpaEntity from(BusinessCertificate domain) {
        CertificateJpaEntity entity = new CertificateJpaEntity();
        entity.id = domain.getId();
        entity.businessProfileId = domain.getBusinessProfileId();
        entity.name = domain.getName();
        entity.fileType = domain.getFileType();
        entity.fileData = domain.getFileData();
        entity.status = domain.getStatus();
        entity.submittedAt = toLocal(domain.getSubmittedAt());
        entity.reviewedAt = toLocal(domain.getReviewedAt());
        entity.reviewNotes = domain.getReviewNotes();
        return entity;
    }

    public BusinessCertificate toDomain() {
        return BusinessCertificate.restore(id, businessProfileId, name, fileType, fileData,
                status, toInstant(submittedAt), toInstant(reviewedAt), reviewNotes);
    }

    private static LocalDateTime toLocal(java.time.Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static java.time.Instant toInstant(LocalDateTime localDateTime) {
        return localDateTime == null ? null : localDateTime.toInstant(ZoneOffset.UTC);
    }

    public UUID getId() {
        return id;
    }

    public UUID getBusinessProfileId() {
        return businessProfileId;
    }

    public String getName() {
        return name;
    }

    public String getFileType() {
        return fileType;
    }

    public byte[] getFileData() {
        return fileData;
    }

    public String getStatus() {
        return status;
    }

    public LocalDateTime getSubmittedAt() {
        return submittedAt;
    }

    public LocalDateTime getReviewedAt() {
        return reviewedAt;
    }

    public String getReviewNotes() {
        return reviewNotes;
    }
}
