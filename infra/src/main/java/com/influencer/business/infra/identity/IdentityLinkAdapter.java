package com.influencer.business.infra.identity;

import com.influencer.business.core.application.port.out.IdentityLinkPort;
import com.influencer.business.core.domain.exception.IdentityLinkException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.Map;
import java.util.UUID;

/**
 * Gọi identity-service để tự link tenant cho caller ngay sau khi họ tạo
 * hồ sơ đầu tiên — user không cần biết profile ID. Fail-closed: use case
 * rollback bù khi {@link IdentityLinkException} được ném ra.
 */
@Component
public class IdentityLinkAdapter implements IdentityLinkPort {

    private final RestClient restClient;
    private final String internalSecret;

    public IdentityLinkAdapter(IdentityLinkProperties properties) {
        this.restClient = RestClient.builder().baseUrl(properties.baseUrl()).build();
        this.internalSecret = properties.internalSecret();
    }

    @Override
    public void linkCaller(UUID callerUserId, UUID businessProfileId) {
        try {
            restClient.put()
                    .uri("/api/v1/internal/users/{id}/business-profile", callerUserId)
                    .header("X-Internal-Secret", internalSecret)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("businessProfileId", businessProfileId))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException e) {
            // Truncate body upstream — khong de response loi chi tiet cua identity
            // (co the chua cau truc noi bo) lan ra ProblemDetail tra ve client.
            String upstream = e.getResponseBodyAsString();
            if (upstream != null && upstream.length() > 200) {
                upstream = upstream.substring(0, 200);
            }
            throw new IdentityLinkException(
                    "Tạo hồ sơ xong nhưng tự link thất bại: " + upstream, e);
        } catch (RestClientException e) {
            throw new IdentityLinkException(
                    "Tạo hồ sơ xong nhưng identity-service không khả dụng để tự link", e);
        }
    }
}
