package com.influencer.business.core.domain.model;

import com.influencer.business.core.domain.exception.DomainRuleViolationException;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Giấy chứng nhận của doanh nghiệp (VD: giấy an toàn thực phẩm) — business
 * upload để chứng minh sản phẩm hợp pháp trước khi quảng bá qua KOC.
 *
 * <p>Trạng thái: PENDING → APPROVED / REJECTED (ADMIN duyệt — chỉ duyệt được
 * 1 lần). File lưu trên object storage MinIO/S3 (SEC-8/BR-8.4) — DB chỉ giữ
 * metadata + object key (filePath), KHÔNG lưu byte[].</p>
 */
public class BusinessCertificate {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";

    private final UUID id;
    private final UUID businessProfileId;
    private final String name;
    private final String fileType;
    private final String filePath;
    private final long fileSize;
    private String status;
    private final Instant submittedAt;
    private Instant reviewedAt;
    private String reviewNotes;

    private BusinessCertificate(UUID id, UUID businessProfileId, String name, String fileType,
                                String filePath, long fileSize, String status, Instant submittedAt,
                                Instant reviewedAt, String reviewNotes) {
        this.id = Objects.requireNonNull(id, "id");
        this.businessProfileId = Objects.requireNonNull(businessProfileId, "businessProfileId");
        this.name = Objects.requireNonNull(name, "name");
        this.fileType = Objects.requireNonNull(fileType, "fileType");
        this.filePath = Objects.requireNonNull(filePath, "filePath");
        this.fileSize = fileSize;
        this.status = Objects.requireNonNull(status, "status");
        this.submittedAt = Objects.requireNonNull(submittedAt, "submittedAt");
        this.reviewedAt = reviewedAt;
        this.reviewNotes = reviewNotes;
    }

    public static BusinessCertificate create(UUID id, UUID businessProfileId, String name,
                                             String fileType, String filePath, long fileSize,
                                             Instant now) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(now, "now");
        return new BusinessCertificate(id, businessProfileId, name, fileType,
                filePath, fileSize, STATUS_PENDING, now, null, null);
    }

    /** Dựng lại từ DB (PersistenceAdapter). */
    public static BusinessCertificate restore(UUID id, UUID businessProfileId, String name,
                                              String fileType, String filePath, long fileSize,
                                              String status, Instant submittedAt, Instant reviewedAt,
                                              String reviewNotes) {
        return new BusinessCertificate(id, businessProfileId, name, fileType, filePath, fileSize,
                status, submittedAt, reviewedAt, reviewNotes);
    }

    /** ADMIN duyệt — chỉ được 1 lần (PENDING → APPROVED/REJECTED). */
    public void review(String newStatus, String notes, Instant now) {
        Objects.requireNonNull(now, "now");
        if (!STATUS_PENDING.equals(status)) {
            throw new DomainRuleViolationException("Giấy chứng nhận đã được xử lý trước đó");
        }
        if (!STATUS_APPROVED.equals(newStatus) && !STATUS_REJECTED.equals(newStatus)) {
            throw new IllegalArgumentException("Trạng thái duyệt phải là APPROVED hoặc REJECTED");
        }
        this.status = newStatus;
        this.reviewedAt = now;
        this.reviewNotes = notes;
    }

    public boolean isApproved() {
        return STATUS_APPROVED.equals(status);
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

    public long getFileSize() {
        return fileSize;
    }

    public String getStatus() {
        return status;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public String getReviewNotes() {
        return reviewNotes;
    }
}
