package com.influencer.business.core.domain.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Sự kiện "Admin từ chối hồ sơ doanh nghiệp" (CF5/FR-08.4).
 * {@code reason} do Admin nhập (≤500 ký tự, đã bọc domain ràng buộc).
 */
public record BusinessProfileRejectedEvent(
        UUID businessId,
        String companyName,
        UUID ownerUserId,
        String ownerEmail,
        String reason,
        UUID adminId,
        Instant reviewedAt) {
}
