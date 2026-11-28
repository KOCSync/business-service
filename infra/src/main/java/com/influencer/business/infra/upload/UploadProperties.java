package com.influencer.business.infra.upload;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Client gọi upload-service (API nội bộ): {@code app.upload.*}.
 * Thiếu secret thì service vẫn khởi động; API nộp / thay file giấy chứng nhận trả 502.
 *
 * @param baseUrl        base URL upload-service, gồm context path (vd {@code http://…/upload})
 * @param internalSecret secret CỦA upload-service cho header X-Internal-Secret (env UPLOAD_INTERNAL_SECRET)
 */
@ConfigurationProperties(prefix = "app.upload")
public record UploadProperties(String baseUrl, String internalSecret) {

    public boolean configured() {
        return baseUrl != null && !baseUrl.isBlank() && internalSecret != null && !internalSecret.isBlank();
    }
}
