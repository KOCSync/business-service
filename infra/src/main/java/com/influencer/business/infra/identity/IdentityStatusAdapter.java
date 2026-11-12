package com.influencer.business.infra.identity;

import com.influencer.business.core.application.port.out.IdentityStatusPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tra trạng thái user ở identity-service: GET /api/v1/internal/users/{id}/status
 * với X-Internal-Secret (dùng chung {@link IdentityLinkProperties}).
 *
 * <p>Cache TTL ngắn để giới hạn số lần gọi: cửa sổ trễ tối đa {@link #CACHE_TTL}
 * kể từ lúc ADMIN ban/lock tới khi business-service phản ánh. Xoá sạch khi cache
 * vượt {@link #MAX_ENTRIES} để không phình vô hạn.</p>
 *
 * <p>Fail-open: identity lỗi/timeout/trả 404 (không tìm thấy user) → Optional.empty()
 * — filter bên nhận quyết định cho qua, vì chữ ký JWT vẫn hợp lệ. Đáp ứng 200
 * là nguồn chân lý: "active" cho qua, "locked"/"banned" bị chặn ở filter.</p>
 */
@Component
public class IdentityStatusAdapter implements IdentityStatusPort {

    private static final Logger log = LoggerFactory.getLogger(IdentityStatusAdapter.class);

    /** Cửa sổ trễ chấp nhận được giữa lúc ban và lúc bị chặn trên service phụ thuộc. */
    static final Duration CACHE_TTL = Duration.ofSeconds(60);
    static final int MAX_ENTRIES = 8_192;

    private final RestClient restClient;
    private final String internalSecret;
    private final Map<UUID, CachedStatus> cache = new ConcurrentHashMap<>();

    private record CachedStatus(String status, long expiresAtMillis) {
    }

    /** Body GET /users/{id}/status của identity-service. */
    record StatusBody(String status) {
    }

    public IdentityStatusAdapter(IdentityLinkProperties properties) {
        this.restClient = RestClient.builder().baseUrl(properties.baseUrl()).build();
        this.internalSecret = properties.internalSecret();
    }

    @Override
    public Optional<String> currentStatus(UUID userId) {
        CachedStatus cached = cache.get(userId);
        long now = System.currentTimeMillis();
        if (cached != null && cached.expiresAtMillis() > now) {
            return Optional.of(cached.status());
        }
        cache.remove(userId);
        String status = fetchStatus(userId);
        if (status == null) {
            return Optional.empty();
        }
        if (cache.size() >= MAX_ENTRIES) {
            evictExpired(now);
        }
        cache.put(userId, new CachedStatus(status, now + CACHE_TTL.toMillis()));
        return Optional.of(status);
    }

    private String fetchStatus(UUID userId) {
        try {
            StatusBody body = restClient.get()
                    .uri("/api/v1/internal/users/{id}/status", userId)
                    .header("X-Internal-Secret", internalSecret)
                    .retrieve()
                    .body(StatusBody.class);
            return body == null || body.status() == null ? null : body.status();
        } catch (RestClientResponseException e) {
            HttpStatusCode code = e.getStatusCode();
            // 404: user không còn ở identity — không có trạng thái để đối chiếu, fail-open + log.
            if (code.is5xxServerError() || code.is4xxClientError()) {
                log.warn("identity-service tra status user {} tra {} — fail-open", userId, code.value());
            }
            return null;
        } catch (RestClientException e) {
            log.warn("identity-service khong kha dung khi tra status user {} — fail-open", userId);
            return null;
        }
    }

    private void evictExpired(long now) {
        Iterator<Map.Entry<UUID, CachedStatus>> it = cache.entrySet().iterator();
        while (it.hasNext() && cache.size() >= MAX_ENTRIES / 2) {
            if (it.next().getValue().expiresAtMillis() <= now) {
                it.remove();
            }
        }
    }
}
