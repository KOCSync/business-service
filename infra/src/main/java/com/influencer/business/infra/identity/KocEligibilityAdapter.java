package com.influencer.business.infra.identity;

import com.influencer.business.core.application.port.out.KocEligibilityPort;
import com.influencer.business.core.domain.exception.UpstreamServiceException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Gọi koc-service (internal endpoint) để lấy điều kiện invite KOC (gate BR-0.1):
 * kycStatus + profileCompleted + socialAccountCount + documentMatched.
 * Dùng chung {@code X-Internal-Secret} với {@link IdentityLinkAdapter}.
 */
@Component
public class KocEligibilityAdapter implements KocEligibilityPort {

    private final RestClient restClient;
    private final String internalSecret;

    public KocEligibilityAdapter(IdentityLinkProperties properties,
                                 @Value("${app.koc.base-url}") String kocBaseUrl) {
        this.restClient = RestClient.builder().baseUrl(kocBaseUrl).build();
        this.internalSecret = properties.internalSecret();
    }

    @Override
    public Optional<KocEligibility> getEligibility(UUID kocId) {
        try {
            Map<String, Object> body = restClient.get()
                    .uri("/api/v1/internal/koc-profiles/{id}/kyc-status", kocId)
                    .header("X-Internal-Secret", internalSecret)
                    .retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() {});
            if (body == null || body.get("kycStatus") == null) {
                return Optional.empty();
            }
            return Optional.of(new KocEligibility(
                    String.valueOf(body.get("kycStatus")),
                    Boolean.TRUE.equals(body.get("profileCompleted")),
                    body.get("socialAccountCount") instanceof Number n ? n.intValue() : 0,
                    body.get("documentMatched") instanceof Boolean b ? b : null));
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 404) {
                return Optional.empty();
            }
            throw new UpstreamServiceException(
                    "koc-service tu choi internal request (HTTP " + e.getStatusCode().value() + ")", e);
        } catch (RestClientException e) {
            throw new UpstreamServiceException(
                    "koc-service khong phan hoi de kiem tra dieu kien invite", e);
        }
    }
}
