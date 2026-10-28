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
 * Go?i koc-service (internal endpoint) de lay dieu kien invite KOC (gate BR-0.1):
 * kycStatus + profileCompleted + socialAccountCount + documentMatched.
 * Gui secret CUA koc-service (app.koc.internal-secret / env KOC_INTERNAL_SECRET)
 * — khac secret identity ma IdentityLinkAdapter dang dung.
 */
@Component
public class KocEligibilityAdapter implements KocEligibilityPort {

    private final RestClient restClient;
    private final String internalSecret;

    public KocEligibilityAdapter(@Value("${app.koc.base-url}") String kocBaseUrl,
                                 @Value("${app.koc.internal-secret}") String kocInternalSecret) {
        this.restClient = RestClient.builder().baseUrl(kocBaseUrl).build();
        if (kocInternalSecret == null || kocInternalSecret.isEmpty()) {
            throw new IllegalStateException(
                    "app.koc.internal-secret (KOC_INTERNAL_SECRET) is required for koc-service calls");
        }
        this.internalSecret = kocInternalSecret;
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
