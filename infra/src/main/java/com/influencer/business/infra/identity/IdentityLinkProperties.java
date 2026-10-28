package com.influencer.business.infra.identity;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Cấu hình client gọi identity-service (F3 + F2): {@code app.identity.*}.
 *
 * <p>F2: bắt buộc {@code IDENTITY_INTERNAL_SECRET} ≥ 16 ký tự — thiếu/rỗng thì
 * service từ chối khởi động, không còn default đoán được.</p>
 *
 * @param baseUrl        Base URL identity-service
 * @param internalSecret Secret CỦA identity-service cho header X-Internal-Secret (auto-link tenant)
 */
@ConfigurationProperties(prefix = "app.identity")
@Validated
public record IdentityLinkProperties(
        @NotBlank String baseUrl,
        @NotBlank @Size(min = 16, max = 128) String internalSecret) {

    /** Guard chạy ngay khi bind — không phụ thuộc validator có đang hoạt động. */
    public IdentityLinkProperties {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalStateException("app.identity.base-url chua duoc cau hinh");
        }
        if (internalSecret == null || internalSecret.length() < 16) {
            throw new IllegalStateException(
                    "IDENTITY_INTERNAL_SECRET chua duoc cau hinh (bat buoc, toi thieu 16 ky tu)");
        }
    }
}
