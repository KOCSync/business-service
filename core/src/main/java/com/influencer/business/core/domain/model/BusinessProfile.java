package com.influencer.business.core.domain.model;

import com.influencer.business.core.domain.exception.DomainRuleViolationException;
import com.influencer.business.core.domain.exception.ReviewStateConflictException;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Aggregate root hồ sơ công ty — Business tự nhập/sửa (FR-01/FR-02).
 * Lưu owner_user_id/owner_email (lấy từ JWT của Business lúc tạo hồ sơ,
 * migration 010) phục vụ email duyệt hồ sơ qua notification-service (F15).
 * Chiều tham chiếu chính vẫn nằm ở identity.users.business_profile_id;
 * owner ở đây là dữ liệu liên hệ để gửi thông báo, không dùng làm join.
 *
 * <p>Không annotation JPA/Lombok — persistence adapter (infra) giữ entity riêng.</p>
 */
public class BusinessProfile {

    private final UUID id;
    private String companyName;
    private String taxCode;
    private String industry;
    private String address;
    private UUID ownerUserId;
    private String ownerEmail;
    private BusinessReviewStatus reviewStatus;
    private String rejectionReason;
    private UUID reviewedBy;
    private Instant reviewedAt;
    private final Instant createdAt;
    private Instant updatedAt;
    /** Optimistic-lock version (JPA @Version) — kỹ thuật, không phải dữ liệu nghiệp vụ. */
    private long version;

    private BusinessProfile(UUID id, String companyName, String taxCode, String industry,
                            String address, UUID ownerUserId, String ownerEmail,
                            BusinessReviewStatus reviewStatus, String rejectionReason,
                            UUID reviewedBy, Instant reviewedAt, Instant createdAt, Instant updatedAt,
                            long version) {
        this.id = Objects.requireNonNull(id, "id");
        this.companyName = requireCompanyName(companyName);
        this.taxCode = normalize(taxCode);
        this.industry = normalize(industry);
        this.address = normalize(address);
        this.ownerUserId = ownerUserId;
        this.ownerEmail = normalizeOwnerEmail(ownerEmail);
        this.reviewStatus = Objects.requireNonNull(reviewStatus, "reviewStatus");
        this.rejectionReason = normalize(rejectionReason);
        this.reviewedBy = reviewedBy;
        this.reviewedAt = reviewedAt;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
        this.version = version;
    }

    public static BusinessProfile create(String companyName, String taxCode, String industry,
                                         String address, Instant now) {
        return create(companyName, taxCode, industry, address, null, null, now);
    }

    /** Tạo hồ sơ kèm owner (user_id + email lấy từ JWT của BUSINESS — F15). */
    public static BusinessProfile create(String companyName, String taxCode, String industry,
                                         String address, UUID ownerUserId, String ownerEmail,
                                         Instant now) {
        Objects.requireNonNull(now, "now");
        return new BusinessProfile(UUID.randomUUID(), companyName, taxCode, industry, address,
                ownerUserId, ownerEmail, BusinessReviewStatus.PENDING, null, null, null,
                now, now, 0L);
    }

    /** Dựng lại từ persistence — không sinh id/timestamp mới. */
    public static BusinessProfile restore(UUID id, String companyName, String taxCode, String industry,
                                          String address, BusinessReviewStatus reviewStatus,
                                          String rejectionReason, UUID reviewedBy, Instant reviewedAt,
                                          Instant createdAt, Instant updatedAt, long version) {
        return restore(id, companyName, taxCode, industry, address, null, null, reviewStatus,
                rejectionReason, reviewedBy, reviewedAt, createdAt, updatedAt, version);
    }

    /** Dựng lại từ persistence (đầy đủ, có owner — migration 010). */
    public static BusinessProfile restore(UUID id, String companyName, String taxCode, String industry,
                                          String address, UUID ownerUserId, String ownerEmail,
                                          BusinessReviewStatus reviewStatus,
                                          String rejectionReason, UUID reviewedBy, Instant reviewedAt,
                                          Instant createdAt, Instant updatedAt, long version) {
        return new BusinessProfile(id, companyName, taxCode, industry, address, ownerUserId,
                ownerEmail, reviewStatus, rejectionReason, reviewedBy, reviewedAt, createdAt,
                updatedAt, version);
    }

    /** Admin patch: field null giữ nguyên; trạng thái duyệt không thay đổi. */
    public void applyAdminPatch(String companyName, String taxCode, String industry, String address, Instant now) {
        applyPatch(companyName, taxCode, industry, address, now);
    }

    private void applyPatch(String companyName, String taxCode, String industry, String address, Instant now) {
        Objects.requireNonNull(now, "now");
        boolean changed = false;

        if (companyName != null) {
            this.companyName = requireCompanyName(companyName);
            changed = true;
        }
        if (taxCode != null) {
            this.taxCode = normalize(taxCode);
            changed = true;
        }
        if (industry != null) {
            this.industry = normalize(industry);
            changed = true;
        }
        if (address != null) {
            this.address = normalize(address);
            changed = true;
        }
        if (changed) {
            this.updatedAt = now;
        }
    }

    /** Gửi lại hồ sơ đã bị từ chối. Hồ sơ mới đã mặc định ở PENDING. */
    public void submitForReview(Instant now) {
        Objects.requireNonNull(now, "now");
        requireStatus(BusinessReviewStatus.REJECTED, "Chỉ hồ sơ bị từ chối mới được gửi duyệt lại");
        reviewStatus = BusinessReviewStatus.PENDING;
        rejectionReason = null;
        reviewedBy = null;
        reviewedAt = null;
        updatedAt = now;
    }

    public void approve(UUID adminId, Instant now) {
        Objects.requireNonNull(adminId, "adminId");
        Objects.requireNonNull(now, "now");
        requireStatus(BusinessReviewStatus.PENDING, "Chỉ hồ sơ đang chờ mới được phê duyệt");
        reviewStatus = BusinessReviewStatus.APPROVED;
        rejectionReason = null;
        reviewedBy = adminId;
        reviewedAt = now;
        updatedAt = now;
    }

    public void reject(UUID adminId, String reason, Instant now) {
        Objects.requireNonNull(adminId, "adminId");
        Objects.requireNonNull(now, "now");
        requireStatus(BusinessReviewStatus.PENDING, "Chỉ hồ sơ đang chờ mới được từ chối");
        String normalizedReason = normalize(reason);
        if (normalizedReason == null) {
            throw new DomainRuleViolationException("rejection reason is required");
        }
        if (normalizedReason.length() > 500) {
            throw new DomainRuleViolationException("rejection reason must not exceed 500 characters");
        }
        reviewStatus = BusinessReviewStatus.REJECTED;
        rejectionReason = normalizedReason;
        reviewedBy = adminId;
        reviewedAt = now;
        updatedAt = now;
    }

    private void requireStatus(BusinessReviewStatus expected, String message) {
        if (reviewStatus != expected) {
            throw new ReviewStateConflictException(message);
        }
    }

    /** Tên công ty là dữ liệu bắt buộc — không cho blank, không cho lưu bản sao trắng/thừa. */
    private static String requireCompanyName(String companyName) {
        String normalized = normalize(companyName);
        if (normalized == null) {
            throw new DomainRuleViolationException("companyName is required");
        }
        return normalized;
    }

    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** Email liên hệ (owner) — trim; rỗng coi như null (hồ sơ cũ chưa backfill). */
    private static String normalizeOwnerEmail(String value) {
        return normalize(value);
    }

    public UUID getId() {
        return id;
    }

    public String getCompanyName() {
        return companyName;
    }

    public String getTaxCode() {
        return taxCode;
    }

    public String getIndustry() {
        return industry;
    }

    public String getAddress() {
        return address;
    }

    public BusinessReviewStatus getReviewStatus() {
        return reviewStatus;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public UUID getReviewedBy() {
        return reviewedBy;
    }

    public UUID getOwnerUserId() {
        return ownerUserId;
    }

    public String getOwnerEmail() {
        return ownerEmail;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public long getVersion() {
        return version;
    }
}
