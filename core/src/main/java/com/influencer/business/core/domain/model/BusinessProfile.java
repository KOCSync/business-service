package com.influencer.business.core.domain.model;

import com.influencer.business.core.domain.exception.DomainRuleViolationException;
import com.influencer.business.core.domain.exception.ReviewStateConflictException;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Aggregate root hÃ¡Â»â€œ sÃ†Â¡ cÃƒÂ´ng ty Ã¢â‚¬â€ Business tÃ¡Â»Â± nhÃ¡ÂºÂ­p/sÃ¡Â»Â­a (FR-01/FR-02).
 * LÃ†Â°u owner_user_id/owner_email (lÃ¡ÂºÂ¥y tÃ¡Â»Â« JWT cÃ¡Â»Â§a Business lÃƒÂºc tÃ¡ÂºÂ¡o hÃ¡Â»â€œ sÃ†Â¡,
 * migration 010) phÃ¡Â»Â¥c vÃ¡Â»Â¥ email duyÃ¡Â»â€¡t hÃ¡Â»â€œ sÃ†Â¡ qua notification-service (F15).
 * ChiÃ¡Â»Âu tham chiÃ¡ÂºÂ¿u chÃƒÂ­nh vÃ¡ÂºÂ«n nÃ¡ÂºÂ±m Ã¡Â»Å¸ identity.users.business_profile_id;
 * owner Ã¡Â»Å¸ Ã„â€˜ÃƒÂ¢y lÃƒÂ  dÃ¡Â»Â¯ liÃ¡Â»â€¡u liÃƒÂªn hÃ¡Â»â€¡ Ã„â€˜Ã¡Â»Æ’ gÃ¡Â»Â­i thÃƒÂ´ng bÃƒÂ¡o, khÃƒÂ´ng dÃƒÂ¹ng lÃƒÂ m join.
 *
 * <p>KhÃƒÂ´ng annotation JPA/Lombok Ã¢â‚¬â€ persistence adapter (infra) giÃ¡Â»Â¯ entity riÃƒÂªng.</p>
 */
public class BusinessProfile {

    private final UUID id;
    private final String code;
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
    private long version;

    private BusinessProfile(UUID id, String code, String companyName, String taxCode, String industry,
                            String address, UUID ownerUserId, String ownerEmail,
                            BusinessReviewStatus reviewStatus, String rejectionReason,
                            UUID reviewedBy, Instant reviewedAt, Instant createdAt, Instant updatedAt,
                            long version) {
        this.id = Objects.requireNonNull(id, "id");
        this.code = Objects.requireNonNull(code, "code");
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

    /** Default code prefix for simple creation (used by tests and legacy flows). */
    private static final String DEFAULT_CODE_PREFIX = "BSN";
    private static final java.security.SecureRandom CODE_RANDOM = new java.security.SecureRandom();

    public static BusinessProfile create(String companyName, String taxCode, String industry,
                                         String address, Instant now) {
        String code = DEFAULT_CODE_PREFIX + String.format("%06d", CODE_RANDOM.nextInt(1_000_000));
        return create(code, companyName, taxCode, industry, address, null, null, now);
    }

    /** TÃ¡ÂºÂ¡o hÃ¡Â»â€œ sÃ†Â¡ kÃƒÂ¨m owner (user_id + email lÃ¡ÂºÂ¥y tÃ¡Â»Â« JWT cÃ¡Â»Â§a BUSINESS Ã¢â‚¬â€ F15). */
    public static BusinessProfile create(String code, String companyName, String taxCode, String industry,
                                         String address, UUID ownerUserId, String ownerEmail,
                                         Instant now) {
        Objects.requireNonNull(now, "now");
        return new BusinessProfile(UUID.randomUUID(), code, companyName, taxCode, industry, address,
                ownerUserId, ownerEmail, BusinessReviewStatus.PENDING, null, null, null,
                now, now, 0L);
    }

    /** DÃ¡Â»Â±ng lÃ¡ÂºÂ¡i tÃ¡Â»Â« persistence Ã¢â‚¬â€ khÃƒÂ´ng sinh id/timestamp mÃ¡Â»â€ºi. */
    public static BusinessProfile restore(UUID id, String code, String companyName, String taxCode, String industry,
                                          String address, BusinessReviewStatus reviewStatus,
                                          String rejectionReason, UUID reviewedBy, Instant reviewedAt,
                                          Instant createdAt, Instant updatedAt, long version) {
        return restore(id, code, companyName, taxCode, industry, address, null, null, reviewStatus,
                rejectionReason, reviewedBy, reviewedAt, createdAt, updatedAt, version);
    }

    /** DÃ¡Â»Â±ng lÃ¡ÂºÂ¡i tÃ¡Â»Â« persistence (Ã„â€˜Ã¡ÂºÂ§y Ã„â€˜Ã¡Â»Â§, cÃƒÂ³ owner Ã¢â‚¬â€ migration 010). */
    public static BusinessProfile restore(UUID id, String code, String companyName, String taxCode, String industry,
                                          String address, UUID ownerUserId, String ownerEmail,
                                          BusinessReviewStatus reviewStatus,
                                          String rejectionReason, UUID reviewedBy, Instant reviewedAt,
                                          Instant createdAt, Instant updatedAt, long version) {
        return new BusinessProfile(id, code, companyName, taxCode, industry, address, ownerUserId,
                ownerEmail, reviewStatus, rejectionReason, reviewedBy, reviewedAt, createdAt,
                updatedAt, version);
    }

    /** Admin patch: field null giÃ¡Â»Â¯ nguyÃƒÂªn; trÃ¡ÂºÂ¡ng thÃƒÂ¡i duyÃ¡Â»â€¡t khÃƒÂ´ng thay Ã„â€˜Ã¡Â»â€¢i. */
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

    /** GÃ¡Â»Â­i lÃ¡ÂºÂ¡i hÃ¡Â»â€œ sÃ†Â¡ Ã„â€˜ÃƒÂ£ bÃ¡Â»â€¹ tÃ¡Â»Â« chÃ¡Â»â€˜i. HÃ¡Â»â€œ sÃ†Â¡ mÃ¡Â»â€ºi Ã„â€˜ÃƒÂ£ mÃ¡ÂºÂ·c Ã„â€˜Ã¡Â»â€¹nh Ã¡Â»Å¸ PENDING. */
    public void submitForReview(Instant now) {
        Objects.requireNonNull(now, "now");
        requireStatus(BusinessReviewStatus.REJECTED, "ChÃ¡Â»â€° hÃ¡Â»â€œ sÃ†Â¡ bÃ¡Â»â€¹ tÃ¡Â»Â« chÃ¡Â»â€˜i mÃ¡Â»â€ºi Ã„â€˜Ã†Â°Ã¡Â»Â£c gÃ¡Â»Â­i duyÃ¡Â»â€¡t lÃ¡ÂºÂ¡i");
        reviewStatus = BusinessReviewStatus.PENDING;
        rejectionReason = null;
        reviewedBy = null;
        reviewedAt = null;
        updatedAt = now;
    }

    public void approve(UUID adminId, Instant now) {
        Objects.requireNonNull(adminId, "adminId");
        Objects.requireNonNull(now, "now");
        requireStatus(BusinessReviewStatus.PENDING, "ChÃ¡Â»â€° hÃ¡Â»â€œ sÃ†Â¡ Ã„â€˜ang chÃ¡Â»Â mÃ¡Â»â€ºi Ã„â€˜Ã†Â°Ã¡Â»Â£c phÃƒÂª duyÃ¡Â»â€¡t");
        reviewStatus = BusinessReviewStatus.APPROVED;
        rejectionReason = null;
        reviewedBy = adminId;
        reviewedAt = now;
        updatedAt = now;
    }

    public void reject(UUID adminId, String reason, Instant now) {
        Objects.requireNonNull(adminId, "adminId");
        Objects.requireNonNull(now, "now");
        requireStatus(BusinessReviewStatus.PENDING, "ChÃ¡Â»â€° hÃ¡Â»â€œ sÃ†Â¡ Ã„â€˜ang chÃ¡Â»Â mÃ¡Â»â€ºi Ã„â€˜Ã†Â°Ã¡Â»Â£c tÃ¡Â»Â« chÃ¡Â»â€˜i");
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

    /** TÃƒÂªn cÃƒÂ´ng ty lÃƒÂ  dÃ¡Â»Â¯ liÃ¡Â»â€¡u bÃ¡ÂºÂ¯t buÃ¡Â»â„¢c Ã¢â‚¬â€ khÃƒÂ´ng cho blank, khÃƒÂ´ng cho lÃ†Â°u bÃ¡ÂºÂ£n sao trÃ¡ÂºÂ¯ng/thÃ¡Â»Â«a. */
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

    /** Email liÃƒÂªn hÃ¡Â»â€¡ (owner) Ã¢â‚¬â€ trim; rÃ¡Â»â€”ng coi nhÃ†Â° null (hÃ¡Â»â€œ sÃ†Â¡ cÃ…Â© chÃ†Â°a backfill). */
    private static String normalizeOwnerEmail(String value) {
        return normalize(value);
    }

    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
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


