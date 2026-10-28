package com.influencer.business.infra.storage;

import com.influencer.business.core.application.port.out.FileStoragePort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;

/**
 * Lưu file trên local disk — tránh phình DB (SEC-8).
 * Signed URL: /api/v1/businesses/certificates/file?path=...&exp=...&sig=...
 * Bật mặc định; tắt khi app.storage.type=s3 (chuyển sang S3FileStorageAdapter).
 */
@Component
@ConditionalOnProperty(name = "app.storage.type", havingValue = "local", matchIfMissing = true)
public class LocalFileStorageAdapter implements FileStoragePort {

    private final Path basePath;
    private final HmacUrlSigner urlSigner;
    private final String publicBaseUrl;

    public LocalFileStorageAdapter(
            @Value("${app.storage.base-path}") String basePath,
            @Value("${app.storage.signed-url-secret}") String signedUrlSecret,
            @Value("${app.storage.public-base-url:http://localhost:8086}") String publicBaseUrl) {
        this.basePath = Path.of(basePath).toAbsolutePath().normalize();
        this.urlSigner = new HmacUrlSigner(signedUrlSecret);
        this.publicBaseUrl = publicBaseUrl;
    }

    @Override
    public String save(String relativePath, InputStream data, long contentLength) {
        // contentLength khong dung cho local — Files.copy doc den EOF.
        try {
            Path target = resolveSafe(relativePath);
            Files.createDirectories(target.getParent());
            Files.copy(data, target, StandardCopyOption.REPLACE_EXISTING);
            return relativePath;
        } catch (IOException e) {
            throw new UncheckedIOException("Không lưu được file: " + relativePath, e);
        }
    }

    @Override
    public String getSignedUrl(String relativePath, Duration ttl) {
        Instant expiresAt = Instant.now().plus(ttl);
        String sig = urlSigner.sign(relativePath, expiresAt);
        return publicBaseUrl + "/api/v1/businesses/certificates/file"
                + "?path=" + URLEncoder.encode(relativePath, StandardCharsets.UTF_8)
                + "&exp=" + expiresAt.getEpochSecond()
                + "&sig=" + URLEncoder.encode(sig, StandardCharsets.UTF_8);
    }

    @Override
    public void delete(String relativePath) {
        try {
            Files.deleteIfExists(resolveSafe(relativePath));
        } catch (IOException e) {
            throw new UncheckedIOException("Không xoá được file: " + relativePath, e);
        }
    }

    @Override
    public InputStream open(String relativePath) {
        try {
            Path path = resolveSafe(relativePath);
            if (!Files.exists(path)) {
                throw new FileNotFoundException("Không tìm thấy file: " + relativePath);
            }
            return Files.newInputStream(path);
        } catch (IOException e) {
            throw new UncheckedIOException("Không đọc được file: " + relativePath, e);
        }
    }

    /** Verify chữ ký + expiry — dùng cho download endpoint (không cần JWT). */
    @Override
    public boolean verifySignedUrl(String relativePath, Instant expiresAt, String signature) {
        return urlSigner.verify(relativePath, expiresAt, signature);
    }

    /** Chống path traversal: resolve rồi check startsWith base. */
    private Path resolveSafe(String relativePath) {
        Path resolved = basePath.resolve(relativePath).normalize();
        if (!resolved.startsWith(basePath)) {
            throw new SecurityException("Path traversal bị chặn: " + relativePath);
        }
        return resolved;
    }
}
