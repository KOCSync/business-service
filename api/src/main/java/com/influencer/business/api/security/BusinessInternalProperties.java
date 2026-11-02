package com.influencer.business.api.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.internal")
public record BusinessInternalProperties(String secret) {

    public BusinessInternalProperties {
        if (secret == null || secret.isBlank() || secret.length() < 16) {
            throw new IllegalArgumentException("BUSINESS_INTERNAL_SECRET must contain at least 16 characters");
        }
    }
}
