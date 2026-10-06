package com.influencer.business.core.application.port.out;

import java.util.UUID;

/**
 * Outbound port: gọi identity-service gắn {@code business_profile_id}
 * cho caller. Ném {@code IdentityLinkException} nếu thất bại.
 */
public interface IdentityLinkPort {

    void linkCaller(UUID callerUserId, UUID businessProfileId);
}
