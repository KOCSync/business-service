package com.influencer.business.infra.messaging;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cấu hình gọi notification-service (app.notification.*).
 * secret: secret CUA notification-service (env NOTIFICATION_INTERNAL_SECRET)
 * theo quy ước SEC-10 — caller dùng secret của service đích.
 * Default rỗng + guard trong adapter: thiếu -> fail-fast khi gửi (best-effort
 * nên chỉ log, nhưng phải rõ ràng), không im lặng trọn đời.
 */
@ConfigurationProperties(prefix = "app.notification")
public record NotificationProperties(String baseUrl, String internalSecret) {

    public NotificationProperties {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalArgumentException("app.notification.base-url (env NOTIFICATION_SERVICE_URL) is required");
        }
    }
}
