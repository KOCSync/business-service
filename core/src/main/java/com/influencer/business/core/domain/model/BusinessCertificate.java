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
 *
 * <p>Giấy mới nộp qua upload-service (Cloudinary): {@code fileId} thay cho {@code filePath}.
 * Bản ghi cũ vẫn có filePath. Đúng một trong hai khác null.</p>
 */
public class BusinessCertificate {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";

    private final UUID id;
    private final UUID businessProfileId;
    private final String name;
    private String fileType;
    private String filePath;
    private UUID fileId;
    private long fileSize;
    private String status;
    private final Instant submittedAt;
    private Instant reviewedAt;
    private String reviewNotes;

    private BusinessCertificate(UUID id, UUID businessProfileId, String name, String fileType,
                                String filePath, UUID fileId, long fileSize, String status,
                                Instant submittedAt, Instant reviewedAt, String reviewNotes) {
        this.id = Objects.requireNonNull(id, "id");
        this.businessProfileId = Objects.requireNonNull(businessProfileId, "businessProfileId");
        this.name = Objects.requireNonNull(name, "name");
        this.fileType = Objects.requireNonNull(fileType, "fileType");
        if (filePath == null && fileId == null) {
            throw new IllegalArgumentException("filePath hoặc fileId bắt buộc");
        }
        this.filePath = filePath;
        this.fileId = fileId;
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
                Objects.requireNonNull(filePath, "filePath"), null, fileSize, STATUS_PENDING, now, null, null);
    }

    /** Giấy nộp qua upload-service: file đã attach vào {@code id} trước khi tạo bản ghi. */
    public static BusinessCertificate createFromUpload(UUID id, UUID businessProfileId, String name,
                                                       String fileType, UUID fileId, long fileSize,
                                                       Instant now) {
        Objects.requireNonNull(now, "now");
        return new BusinessCertificate(id, businessProfileId, name, fileType,
                null, Objects.requireNonNull(fileId, "fileId"), fileSize, STATUS_PENDING, now, null, null);
    }

    /** Dựng lại từ DB (PersistenceAdapter). */
    public static BusinessCertificate restore(UUID id, UUID businessProfileId, String name,
                                              String fileType, String filePath, UUID fileId,
                                              long fileSize, String status, Instant submittedAt,
                                              Instant reviewedAt, String reviewNotes) {
        return new BusinessCertificate(id, businessProfileId, name, fileType, filePath, fileId,
                fileSize, status, submittedAt, reviewedAt, reviewNotes);
    }

    /**
     * Thay file (file mới đã attach vào giấy này). Giấy đã APPROVED thì không thay được: ADMIN đã duyệt
     * đúng file đó. Giấy PENDING / REJECTED quay về PENDING để duyệt lại file mới.
     */
    public void replaceFile(UUID newFileId, String newFileType, long newFileSize) {
        Objects.requireNonNull(newFileId, "newFileId");
        requireFileReplaceable();
        if (newFileId.equals(fileId)) {
            throw new IllegalArgumentException("File mới trùng file hiện tại");
        }
        this.fileId = newFileId;
        this.filePath = null;
        this.fileType = Objects.requireNonNull(newFileType, "newFileType");
        this.fileSize = newFileSize;
        this.status = STATUS_PENDING;
        this.reviewedAt = null;
        this.reviewNotes = null;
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

    public void requireFileReplaceable() {
        if (isApproved()) {
            throw new DomainRuleViolationException(
                    "Giấy chứng nhận đã được duyệt, không thay file được — tải lên giấy mới");
        }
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

    /** File trên upload-service; null với giấy cũ lưu trên object storage (filePath). */
    public UUID getFileId() {
        return fileId;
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
