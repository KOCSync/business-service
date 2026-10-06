package com.influencer.business.core.application.port.in;

import com.influencer.business.core.domain.model.UserRole;

import java.util.UUID;

/**
 * Ai đang gọi use case — lấy từ JWT do identity-service cấp.
 * {@code businessProfileId} = tenant boundary (BR-8.3), null nếu chưa link.
 */
public record Actor(UUID userId, UserRole role, UUID businessProfileId) {
}
