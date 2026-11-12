package com.influencer.business.infra.messaging;

import com.influencer.business.core.application.port.out.BusinessNotificationPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;

/**
 * Adapter gọi POST /api/v1/internal/notifications/send của notification-service
 * (port 8089). Payload khớp hợp đồng internal: userId, title, body, type,
 * email, data. Lỗi transport/4xx5xx nuốt + log (best-effort — không lan vào
 * flow duyệt hồ sơ; Admin response giữ nguyên).
 */
public class NotificationRestClientAdapter implements BusinessNotificationPort {

    private static final Logger LOG = Logger.getLogger(NotificationRestClientAdapter.class.getName());

    private final RestClient restClient;
    private final String secret;

    public NotificationRestClientAdapter(RestClient.Builder builder,
                                         NotificationProperties properties) {
        if (properties.internalSecret() == null || properties.internalSecret().isBlank()) {
            throw new IllegalArgumentException(
                    "app.notification.internal-secret (env NOTIFICATION_INTERNAL_SECRET) is required");
        }
        this.restClient = builder
                .baseUrl(properties.baseUrl())
                .build();
        this.secret = properties.internalSecret();
    }

    @Override
    public void notifyProfileApproved(UUID ownerUserId, String ownerEmail, String companyName) {
        send(ownerUserId, ownerEmail, "BUSINESS_PROFILE_APPROVED", "Hồ sơ doanh nghiệp đã được duyệt",
                "Hồ sơ \"" + companyName + "\" của bạn đã được duyệt. Bạn có thể bắt đầu mời KOC "
                        + "tham gia chiến dịch.");
    }

    @Override
    public void notifyProfileRejected(UUID ownerUserId, String ownerEmail, String companyName,
                                      String reason) {
        send(ownerUserId, ownerEmail, "BUSINESS_PROFILE_REJECTED", "Hồ sơ doanh nghiệp bị từ chối",
                "Hồ sơ \"" + companyName + "\" của bạn bị từ chối. Lý do: " + reason
                        + ". Vui lòng chỉnh sửa và gửi duyệt lại.");
    }

    private void send(UUID userId, String email, String type, String title, String body) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("userId", userId);
        payload.put("title", title);
        payload.put("body", body);
        payload.put("type", type);
        if (email != null && !email.isBlank()) {
            payload.put("email", email);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        payload.put("data", data);

        try {
            restClient.post()
                    .uri(URI.create("/api/v1/internal/notifications/send"))
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .header("X-Internal-Secret", secret)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
            LOG.info("Đã gửi thông báo " + type + " cho user " + userId);
        } catch (RuntimeException e) {
            LOG.warning("Gửi thông báo " + type + " cho user " + userId + " thất bại: " + e.getMessage());
        }
    }
}
