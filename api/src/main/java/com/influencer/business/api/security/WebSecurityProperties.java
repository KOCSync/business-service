package com.influencer.business.api.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cấu hình bảo vệ web (F3): gom {@code app.security.*} thành một record
 * {@code @ConfigurationProperties} thay vì {@code @Value} rải rác — type-safe,
 * đổi cấu hình ở một chỗ, có autocomplete của IDE.
 *
 * @param jwkSetUri      JWKS của identity-service (verify RS256)
 * @param allowedOrigins CORS origins, phân cách bằng dấu phẩy
 */
@ConfigurationProperties(prefix = "app.security")
public record WebSecurityProperties(String jwkSetUri, String allowedOrigins) {
}
