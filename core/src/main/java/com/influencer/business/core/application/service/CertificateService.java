package com.influencer.business.core.application.service;

import com.influencer.business.core.application.port.in.Actor;
import com.influencer.business.core.application.port.in.ManageCertificateUseCase;
import com.influencer.business.core.application.port.out.BusinessAuditLogPort;
import com.influencer.business.core.application.port.out.CertificateRepositoryPort;
import com.influencer.business.core.application.port.out.FileStoragePort;
import com.influencer.business.core.domain.exception.OperationNotPermittedException;
import com.influencer.business.core.domain.model.BusinessAuditEventType;
import com.influencer.business.core.domain.model.BusinessAuditLog;
import com.influencer.business.core.domain.model.BusinessCertificate;

import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Upload / xem giấy chứng nhận — doanh nghiệp phải có ít nhất 1 giấy
 * APPROVED ("viewable") trước khi được mời KOC quảng bá sản phẩm.
 *
 * <p>SEC-8/BR-8.4: file lưu trên object storage (MinIO/S3) qua FileStoragePort —
 * DB chỉ giữ metadata + object key, không lưu byte[] trong PostgreSQL.</p>
 */
public class CertificateService implements ManageCertificateUseCase {

    /** Giới hạn file — tránh lạm dụng storage. */
    private static final int MAX_FILE_BYTES = 5 * 1024 * 1024;
    private static final Duration SIGNED_URL_TTL = Duration.ofMinutes(5);

    private final CertificateRepositoryPort certificateRepository;
    private final FileStoragePort fileStorage;
    private final BusinessAuditLogPort auditLog;
    private final Clock clock;

    public CertificateService(CertificateRepositoryPort certificateRepository,
                              FileStoragePort fileStorage,
                              BusinessAuditLogPort auditLog,
                              Clock clock) {
        this.certificateRepository = Objects.requireNonNull(certificateRepository, "certificateRepository");
        this.fileStorage = Objects.requireNonNull(fileStorage, "fileStorage");
        this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public BusinessCertificate upload(Actor actor, UploadCommand command) {
        requireProfile(actor);
        if (command == null || command.name() == null || command.name().isBlank()) {
            throw new IllegalArgumentException("name is required");
        }
        if (command.fileData() == null || command.fileData().length == 0) {
            throw new IllegalArgumentException("file is required");
        }
        if (command.fileData().length > MAX_FILE_BYTES) {
            throw new IllegalArgumentException("File tối đa 5MB");
        }
        if (command.fileType() == null || command.fileType().isBlank()) {
            throw new IllegalArgumentException("fileType is required");
        }

        // SEC-8/BR-8.4 — lưu file lên object storage (MinIO/S3), DB chỉ giữ metadata + object key.
        // ByteArrayInputStream.close() la no-op — khong can try-with-resources.
        UUID certId = UUID.randomUUID();
        String safeFilename = sanitizeFilename(command.originalFilename());
        String relativePath = actor.businessProfileId() + "/" + certId + "/" + safeFilename;
        fileStorage.save(relativePath, new ByteArrayInputStream(command.fileData()),
                command.fileData().length);

        BusinessCertificate saved = certificateRepository.save(BusinessCertificate.create(
                certId, actor.businessProfileId(), command.name().trim(), command.fileType(),
                relativePath, command.fileData().length, clock.instant()));
        auditLog.append(BusinessAuditLog.append(actor.businessProfileId(),
                BusinessAuditLog.ENTITY_CERTIFICATE, saved.getId(),
                BusinessAuditEventType.CERTIFICATE_UPLOADED, null, BusinessCertificate.STATUS_PENDING,
                actor.userId(),
                BusinessAuditLog.json("name", saved.getName(), "fileType", saved.getFileType()),
                clock.instant()));
        return saved;
    }

    @Override
    public List<BusinessCertificate> listByBusiness(UUID businessProfileId) {
        return certificateRepository.findByBusinessProfileId(businessProfileId);
    }

    @Override
    public List<BusinessCertificate> listMine(Actor actor) {
        requireProfile(actor);
        return certificateRepository.findByBusinessProfileId(actor.businessProfileId());
    }

    @Override
    public boolean hasApprovedCertificate(Actor actor) {
        requireProfile(actor);
        return certificateRepository.existsApprovedByBusinessProfileId(actor.businessProfileId());
    }

    /** Tạo signed URL cho certificate (gọi từ controller download). */
    public String getSignedUrl(BusinessCertificate certificate, Duration ttl) {
        return fileStorage.getSignedUrl(certificate.getFilePath(), ttl);
    }

    /** Mở stream đọc file (gọi từ controller download). */
    public java.io.InputStream openFile(BusinessCertificate certificate) {
        return fileStorage.open(certificate.getFilePath());
    }

    /** Tenant boundary BR-8.3 — chưa link doanh nghiệp thì không thao tác được. */
    private static void requireProfile(Actor actor) {
        if (actor == null || actor.businessProfileId() == null) {
            throw new OperationNotPermittedException(
                    "Tài khoản chưa liên kết doanh nghiệp - tạo hồ sơ trước khi dùng");
        }
    }

    /** Đổi tên file bất kỳ sang tên an toàn — lowercase, không path separator. */
    private static String sanitizeFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return "file";
        }
        String base = filename.trim();
        // Bỏ path nếu client gửi path đầy đủ.
        int lastSlash = Math.max(base.lastIndexOf('/'), base.lastIndexOf('\\'));
        if (lastSlash >= 0) {
            base = base.substring(lastSlash + 1);
        }
        // Chỉ giữ [a-z0-9._-], thay ký tự khác bằng _.
        String sanitized = base.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
        if (sanitized.isBlank() || sanitized.equals(".") || sanitized.equals("..")) {
            return "file";
        }
        return sanitized;
    }
}
