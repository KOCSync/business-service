package com.influencer.business.core.application.port.out;

import java.util.UUID;

/**
 * Port gửi thông báo người dùng (outbound) — gọi notification-service
 * internal API. Listener AFTER_COMMIT ở infra là caller duy nhất; lỗi
 * transport phải nuốt inner (best-effort), không lan vào response Admin.
 */
public interface BusinessNotificationPort {

    void notifyProfileApproved(UUID ownerUserId, String ownerEmail,
                               String companyName);

    void notifyProfileRejected(UUID ownerUserId, String ownerEmail,
                               String companyName, String reason);
}
