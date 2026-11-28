package com.influencer.business.infra.upload;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.influencer.business.core.application.port.out.UploadFilePort;
import com.influencer.business.core.domain.exception.DomainRuleViolationException;
import com.influencer.business.core.domain.exception.OperationNotPermittedException;
import com.influencer.business.core.domain.exception.UpstreamServiceException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** upload-service {@code /api/v1/internal/files/**} (X-Internal-Secret + X-Caller). */
@Component
public class UploadServiceAdapter implements UploadFilePort {

    private static final String CALLER = "business-service";

    private final UploadProperties properties;
    private final RestClient restClient;

    public UploadServiceAdapter(UploadProperties properties) {
        this.properties = properties;
        RestClient.Builder builder = RestClient.builder()
                .defaultHeader("X-Caller", CALLER);
        if (properties.configured()) {
            builder.baseUrl(properties.baseUrl()).defaultHeader("X-Internal-Secret", properties.internalSecret());
        }
        this.restClient = builder.build();
    }

    /** InternalFileResponse của upload-service — chỉ lấy trường cần. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record FileResponse(UUID fileId, String status, String contentType, String format, Long bytes) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record UrlResponse(String url) {
    }

    @Override
    public AttachedFile attachCertificate(UUID fileId, UUID ownerUserId, UUID certificateId) {
        requireConfigured();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("ownerUserId", ownerUserId);
        body.put("purpose", PURPOSE_CERTIFICATE);
        body.put("entityType", ENTITY_CERTIFICATE);
        body.put("entityId", certificateId);
        FileResponse file = call("gắn file", () -> restClient.post()
                .uri("/api/v1/internal/files/{fileId}/attach", fileId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(FileResponse.class));
        if (file == null) {
            throw new UpstreamServiceException("upload-service trả phản hồi rỗng khi gắn file");
        }
        return toAttached(fileId, file);
    }

    static AttachedFile toAttached(UUID fileId, FileResponse file) {
        long bytes = file.bytes() == null ? 0 : file.bytes();
        return new AttachedFile(file.fileId() == null ? fileId : file.fileId(),
                contentType(file.format(), file.contentType()), bytes);
    }

    /** Ưu tiên định dạng thật Cloudinary trả về, không tin contentType client khai. */
    static String contentType(String format, String declared) {
        String f = format == null ? "" : format.toLowerCase(Locale.ROOT);
        return switch (f) {
            case "pdf" -> "application/pdf";
            case "jpg", "jpeg" -> "image/jpeg";
            case "png" -> "image/png";
            default -> declared == null || declared.isBlank() ? "application/octet-stream" : declared;
        };
    }

    @Override
    public String signedUrl(UUID fileId, Duration ttl) {
        requireConfigured();
        UrlResponse r = call("lấy link file", () -> restClient.get()
                .uri("/api/v1/internal/files/{fileId}/url?ttl={ttl}", fileId, ttl.toSeconds())
                .retrieve()
                .body(UrlResponse.class));
        return r == null ? null : r.url();
    }

    @Override
    public void delete(UUID fileId) {
        requireConfigured();
        call("xoá file", () -> restClient.delete()
                .uri("/api/v1/internal/files/{fileId}", fileId)
                .retrieve()
                .toBodilessEntity());
    }

    private void requireConfigured() {
        if (!properties.configured()) {
            throw new UpstreamServiceException("upload-service chưa được cấu hình (UPLOAD_BASE_URL / UPLOAD_INTERNAL_SECRET)");
        }
    }

    private static <T> T call(String action, java.util.function.Supplier<T> request) {
        try {
            return request.get();
        } catch (RestClientResponseException e) {
            throw mapError(action, e.getStatusCode().value());
        } catch (RestClientException e) {
            throw new UpstreamServiceException("upload-service không khả dụng khi " + action, e);
        }
    }

    static RuntimeException mapError(String action, int status) {
        return switch (status) {
            case 403 -> new OperationNotPermittedException("File không thuộc tài khoản này hoặc không phải giấy chứng nhận");
            case 404 -> new IllegalArgumentException("Không tìm thấy file trên upload-service");
            case 400, 409 -> new DomainRuleViolationException("File chưa tải lên xong, đã hết hạn hoặc đã dùng cho bản ghi khác");
            default -> new UpstreamServiceException("upload-service lỗi khi " + action + " (HTTP " + status + ")");
        };
    }
}
