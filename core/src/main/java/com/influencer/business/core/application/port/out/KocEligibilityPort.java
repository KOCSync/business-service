package com.influencer.business.core.application.port.out;

import java.util.Optional;
import java.util.UUID;

/**
 * Outbound: tra điều kiện invite của KOC qua koc-service (internal endpoint)
 * — gate BR-0.1: hồ sơ hoàn thiện + liên kết MXH + KYC APPROVED + CCCD khớp thuế.
 */
public interface KocEligibilityPort {

    /**
     * KOC_eligibility để mời hợp tác.
     *
     * @param kycStatus         tên enum KYC (PENDING, APPROVED, ...)
     * @param profileCompleted  hồ sơ cá nhân hoàn thiện (BR-0.1)
     * @param socialAccountCount số tài khoản MXH đã liên kết (BR-0.1)
     * @param documentMatched   CCCD khai báo khớp CCCD verify: true/false;
     *                          null = chưa có gì để so (chưa KYC/chưa khai thuế)
     */
    record KocEligibility(String kycStatus, boolean profileCompleted,
                          int socialAccountCount, Boolean documentMatched) {
    }

    /** Empty = không tìm thấy hồ sơ KOC. */
    Optional<KocEligibility> getEligibility(UUID kocId);
}
