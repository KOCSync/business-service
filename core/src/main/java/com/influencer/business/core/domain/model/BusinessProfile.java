package com.influencer.business.core.domain.model;

import com.influencer.business.core.domain.exception.DomainRuleViolationException;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Aggregate root hồ sơ công ty — Business tự nhập/sửa (FR-01/FR-02).
 * Không lưu user_id: chiều tham chiếu duy nhất nằm ở
 * identity.users.business_profile_id trỏ về đây.
 *
 * <p>Không annotation JPA/Lombok — persistence adapter (infra) giữ entity riêng.</p>
 */
public class BusinessProfile {

    private final UUID id;
    private String companyName;
    private String taxCode;
    private String industry;
    private String address;
    private final Instant createdAt;
    private Instant updatedAt;
    /** Optimistic-lock version (JPA @Version) — kỹ thuật, không phải dữ liệu nghiệp vụ. */
    private long version;

    private BusinessProfile(UUID id, String companyName, String taxCode, String industry,
                            String address, Instant createdAt, Instant updatedAt, long version) {
        this.id = Objects.requireNonNull(id, "id");
        this.companyName = requireCompanyName(companyName);
        this.taxCode = normalize(taxCode);
        this.industry = normalize(industry);
        this.address = normalize(address);
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
        this.version = version;
    }

    public static BusinessProfile create(String companyName, String taxCode, String industry,
                                         String address, Instant now) {
        Objects.requireNonNull(now, "now");
        return new BusinessProfile(UUID.randomUUID(), companyName, taxCode, industry, address, now, now, 0L);
    }

    /** Dựng lại từ persistence — không sinh id/timestamp mới. */
    public static BusinessProfile restore(UUID id, String companyName, String taxCode, String industry,
                                          String address, Instant createdAt, Instant updatedAt, long version) {
        return new BusinessProfile(id, companyName, taxCode, industry, address, createdAt, updatedAt, version);
    }

    /**
     * Patch: field null = giữ nguyên giá trị cũ. Chỉ chạm updatedAt khi có thay đổi thật.
     */
    public void applyPatch(String companyName, String taxCode, String industry, String address, Instant now) {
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
