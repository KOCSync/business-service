package com.influencer.business.core.application.port.out;

import java.util.Optional;
import java.util.UUID;

/**
 * Tra trạng thái hiện hành của identity user — dùng để chặn BANNED/LOCKED
 * còn giữ JWT cũ còn hạn (token không có cơ chế thu hồi).
 */
public interface IdentityStatusPort {

    /**
     * @return trạng thái hiện hành ("active"/"locked"/"banned");
     *         Optional.empty() = không xác định được (identity lỗi / user không tìm thấy) —
     *         caller quyết định fail-open vì chữ ký JWT vẫn hợp lệ.
     */
    Optional<String> currentStatus(UUID userId);
}
