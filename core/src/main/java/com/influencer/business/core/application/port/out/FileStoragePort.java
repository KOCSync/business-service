package com.influencer.business.core.application.port.out;

import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;

/**
 * Outbound port cho file storage (SEC-8/BR-8.4 — file KHÔNG lưu trong DB).
 * Adapter: S3FileStorageAdapter (MinIO/S3 — mặc định, presigned URL) hoặc
 * LocalFileStorageAdapter (local disk + HMAC signed URL, chỉ khi STORAGE_TYPE=local).
 */
public interface FileStoragePort {

    /** Lưu stream vào relativePath — contentLength bắt buộc (AWS SDK không nhận -1). */
    String save(String relativePath, InputStream data, long contentLength);

    /** Tạo signed URL (short-lived) cho download — không cần JWT. */
    String getSignedUrl(String relativePath, Duration ttl);

    /** Xoá file theo relative path. */
    void delete(String relativePath);

    /** Mở stream đọc file theo relative path. */
    InputStream open(String relativePath);

    /** Verify chữ ký + expiry của signed URL — dùng cho download endpoint. */
    boolean verifySignedUrl(String relativePath, Instant expiresAt, String signature);
}
