package com.influencer.business.api.web;

import com.influencer.business.api.security.BusinessInternalProperties;
import com.influencer.business.api.web.dto.BusinessReviewStatusResponse;
import com.influencer.business.core.application.port.in.GetBusinessProfileQuery;
import com.influencer.business.core.domain.exception.OperationNotPermittedException;
import com.influencer.business.core.domain.model.BusinessProfile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/internal/businesses")
public class InternalBusinessController {

    private final GetBusinessProfileQuery query;
    private final byte[] expectedSecret;

    public InternalBusinessController(GetBusinessProfileQuery query, BusinessInternalProperties properties) {
        this.query = query;
        this.expectedSecret = properties.secret().getBytes(StandardCharsets.UTF_8);
    }

    @GetMapping("/{id}/review-status")
    public BusinessReviewStatusResponse getReviewStatus(
            @PathVariable UUID id,
            @RequestHeader(name = "X-Internal-Secret", required = false) String secret) {
        verifySecret(secret);
        BusinessProfile profile = query.getById(id);
        return new BusinessReviewStatusResponse(profile.getId(), profile.getReviewStatus());
    }

    /**
     * Tra c&#x1B0;u business profile theo code (mã h&#x1ED3; s&#x1A1;).
     * Dùng cho campaign-service và các internal service khác.
     */
    @GetMapping("/by-code/{code}")
    public Map<String, Object> findByCode(@PathVariable String code,
                                            @RequestHeader(name = "X-Internal-Secret", required = false)
                                            String secret) {
        verifySecret(secret);
        var profile = query.getByCode(code);
        return Map.of(
                "id", profile.getId().toString(),
                "companyName", profile.getCompanyName());
    }

    @GetMapping("/{id}/code")
    public Map<String, String> getCode(
            @PathVariable UUID id,
            @RequestHeader(name = "X-Internal-Secret", required = false) String secret) {
        verifySecret(secret);
        return Map.of("code", query.getById(id).getCode());
    }

    private void verifySecret(String supplied) {
        byte[] actual = supplied == null
                ? new byte[0]
                : supplied.getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expectedSecret, actual)) {
            throw new OperationNotPermittedException("Invalid internal secret");
        }
    }
}
