package com.influencer.business.infra.persistence;

import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import jakarta.persistence.EntityListeners;
import com.influencer.business.core.domain.model.BusinessCertificate;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Entity JPA riêng cho bảng {@code business_certificates} — tách khỏi domain
 * {@code BusinessCertificate} (core) để core không dính JPA.
 *
 * <p>SEC-8/BR-8.4: file lưu trên object storage MinIO/S3 — DB chỉ giữ metadata
 * + object key (file_path), không có cột bytea.
 * Mapping thời gian: domain Instant (UTC) ↔ LocalDateTime (timestamp without tz).</p>
 *
 * <p><b>Tenant isolation (A1):</b> Hibernate Filter "tenantFilter" tự thêm
 * {@code business_profile_id = :tenantId} vào mọi query — không phụ thuộc
 * việc service có nhớ gọi filter hay không.</p>
 */
@Entity
@Table(name = "business_certificates")
@FilterDef(name = "tenantFilter", parameters = @ParamDef(name = "tenantId", type = UUID.class))
@Filter(name = "tenantFilter", condition = "business_profile_id = :tenantId")
@EntityListeners(AuditingEntityListener.class)
public class CertificateJpaEntity {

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


    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "business_profile_id", nullable = false)
    private UUID businessProfileId;

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    @Column(name = "file_type", nullable = false, length = 100)
    private String fileType;

    /** Giấy cũ trên object storage; null với giấy nộp qua upload-service. */
    @Column(name = "file_path", length = 500)
    private String filePath;

    /** File trên upload-service; null với giấy cũ. */
    @Column(name = "file_id")
    private UUID fileId;

    @Column(name = "file_size")
    private Long fileSize;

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
        entity.filePath = domain.getFilePath();
        entity.fileId = domain.getFileId();
        entity.fileSize = domain.getFileSize();
        entity.status = domain.getStatus();
        entity.submittedAt = toLocal(domain.getSubmittedAt());
        entity.reviewedAt = toLocal(domain.getReviewedAt());
        entity.reviewNotes = domain.getReviewNotes();
        return entity;
    }

    public BusinessCertificate toDomain() {
        return BusinessCertificate.restore(id, businessProfileId, name, fileType, filePath, fileId,
                fileSize == null ? 0 : fileSize, status,
                toInstant(submittedAt), toInstant(reviewedAt), reviewNotes);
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

    public String getFilePath() {
        return filePath;
    }

    public UUID getFileId() {
        return fileId;
    }

    public Long getFileSize() {
        return fileSize;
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
