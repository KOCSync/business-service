package com.influencer.business.core.domain.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Sự kiện "Admin duyệt hồ sơ doanh nghiệp" (CF5/FR-08.3).
 * Phát sau khi {@code approve()} lưu thành công; listener AFTER_COMMIT
 * dùng ownerUserId/ownerEmail để gửi email qua notification-service.
 * Hồ sơ cũ (trước migration 010) không có owner — listener sẽ bỏ qua.
 */
public record BusinessProfileApprovedEvent(
        UUID businessId,
        String companyName,
        UUID ownerUserId,
        String ownerEmail,
        UUID adminId,
        Instant reviewedAt) {
}
