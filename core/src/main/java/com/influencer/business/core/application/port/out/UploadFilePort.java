package com.influencer.business.core.application.port.out;

import java.time.Duration;
import java.util.UUID;

/**
 * upload-service (API nội bộ): file giấy chứng nhận do trình duyệt upload thẳng lên Cloudinary.
 * Adapter ném OperationNotPermittedException (file không thuộc người gọi / sai mục đích),
 * IllegalArgumentException (không có file), DomainRuleViolationException (file chưa sẵn sàng),
 * UpstreamServiceException (upload-service lỗi / chưa cấu hình).
 */
public interface UploadFilePort {

    String PURPOSE_CERTIFICATE = "BUSINESS_CERTIFICATE";
    String ENTITY_CERTIFICATE = "certificate";

    /** File đã xác nhận trên upload-service. contentType suy từ định dạng thật (Cloudinary). */
    record AttachedFile(UUID fileId, String contentType, long bytes) {
    }

    /** Gắn file vào giấy chứng nhận; gọi lại cùng giấy thì không đổi gì. */
    AttachedFile attachCertificate(UUID fileId, UUID ownerUserId, UUID certificateId);

    String signedUrl(UUID fileId, Duration ttl);

    /** Xoá file (bù khi lưu giấy lỗi sau khi đã attach). */
    void delete(UUID fileId);
}
