package com.influencer.business.core.application.service;

import com.influencer.business.core.application.port.in.Actor;
import com.influencer.business.core.application.port.in.ManageCertificateUseCase;
import com.influencer.business.core.application.port.out.BusinessAuditLogPort;
import com.influencer.business.core.application.port.out.CertificateRepositoryPort;
import com.influencer.business.core.application.port.out.FileStoragePort;
import com.influencer.business.core.application.port.out.UploadFilePort;
import com.influencer.business.core.domain.event.FileReplacedEvent;
import com.influencer.business.core.domain.exception.CertificateNotFoundException;
import com.influencer.business.core.domain.exception.OperationNotPermittedException;
import com.influencer.business.core.domain.model.BusinessAuditEventType;
import com.influencer.business.core.domain.model.BusinessAuditLog;
import com.influencer.business.core.domain.model.BusinessCertificate;

import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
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
    /** Khớp cột business_certificates.name (length = 200) và @Size của from-upload. */
    private static final int MAX_NAME_LENGTH = 200;
    /** Độ dài tối đa tên file lưu trên storage (sau khi làm sạch). */
    private static final int MAX_FILENAME_LENGTH = 100;
    /**
     * Loại file giấy chứng nhận được nhận qua multipart: content-type → các đuôi hợp lệ.
     * Kiểm CẢ content-type lẫn đuôi (và phải khớp cặp) — chặn .exe/.html/.js... lưu lên storage.
     */
    private static final Map<String, Set<String>> ALLOWED_TYPES = Map.of(
            "application/pdf", Set.of("pdf"),
            "image/jpeg", Set.of("jpg", "jpeg"),
            "image/png", Set.of("png"),
            "image/webp", Set.of("webp"));

    private final CertificateRepositoryPort certificateRepository;
    private final FileStoragePort fileStorage;
    private final BusinessAuditLogPort auditLog;
    private final Clock clock;
    private final UploadFilePort uploadFiles;
    private static final System.Logger log = System.getLogger(CertificateService.class.getName());

    public CertificateService(CertificateRepositoryPort certificateRepository,
                              FileStoragePort fileStorage,
                              BusinessAuditLogPort auditLog,
                              Clock clock,
                              UploadFilePort uploadFiles) {
        this.certificateRepository = Objects.requireNonNull(certificateRepository, "certificateRepository");
        this.fileStorage = Objects.requireNonNull(fileStorage, "fileStorage");
        this.uploadFiles = Objects.requireNonNull(uploadFiles, "uploadFiles");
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
        if (command.name().trim().length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("name tối đa " + MAX_NAME_LENGTH + " ký tự");
        }
        String fileType = normalizeContentType(command.fileType());
        String safeFilename = sanitizeFilename(command.originalFilename());
        requireAllowedType(fileType, safeFilename);

        // SEC-8/BR-8.4 — lưu file lên object storage (MinIO/S3), DB chỉ giữ metadata + object key.
        // ByteArrayInputStream.close() la no-op — khong can try-with-resources.
        UUID certId = UUID.randomUUID();
        String relativePath = actor.businessProfileId() + "/" + certId + "/" + safeFilename;
        fileStorage.save(relativePath, new ByteArrayInputStream(command.fileData()),
                command.fileData().length);

        BusinessCertificate saved = certificateRepository.save(BusinessCertificate.create(
                certId, actor.businessProfileId(), command.name().trim(), fileType,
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
    public BusinessCertificate submitFromUpload(Actor actor, FromUploadCommand command) {
        requireProfile(actor);
        if (command == null || command.name() == null || command.name().isBlank()) {
            throw new IllegalArgumentException("name is required");
        }
        if (command.fileId() == null) {
            throw new IllegalArgumentException("fileId is required");
        }
        UUID certId = UUID.randomUUID();
        UploadFilePort.AttachedFile file = uploadFiles.attachCertificate(command.fileId(), actor.userId(), certId);
        BusinessCertificate saved;
        try {
            saved = certificateRepository.save(BusinessCertificate.createFromUpload(
                    certId, actor.businessProfileId(), command.name().trim(), file.contentType(),
                    file.fileId(), file.bytes(), clock.instant()));
        } catch (RuntimeException e) {
            deleteQuietly(file.fileId());   // file đã gắn vào giấy không tồn tại → xoá cho khỏi mồ côi
            throw e;
        }
        auditLog.append(BusinessAuditLog.append(actor.businessProfileId(),
                BusinessAuditLog.ENTITY_CERTIFICATE, saved.getId(),
                BusinessAuditEventType.CERTIFICATE_UPLOADED, null, BusinessCertificate.STATUS_PENDING,
                actor.userId(),
                BusinessAuditLog.json("name", saved.getName(), "fileType", saved.getFileType()),
                clock.instant()));
        return saved;
    }

    @Override
    public BusinessCertificate replaceFile(Actor actor, UUID certificateId, UUID newFileId) {
        requireProfile(actor);
        if (certificateId == null || newFileId == null) {
            throw new IllegalArgumentException("certificateId, fileId is required");
        }
        BusinessCertificate cert = certificateRepository.findById(certificateId)
                .filter(c -> c.getBusinessProfileId().equals(actor.businessProfileId()))
                .orElseThrow(() -> new CertificateNotFoundException("Không tìm thấy giấy chứng nhận"));
        UUID oldFileId = cert.getFileId();
        String oldFilePath = cert.getFilePath();
        String oldStatus = cert.getStatus();
        if (newFileId.equals(oldFileId)) {
            return cert;   // gọi lại cùng file
        }
        cert.requireFileReplaceable();   // kiểm trước khi attach file mới

        UploadFilePort.AttachedFile file = uploadFiles.attachCertificate(newFileId, actor.userId(), certificateId);
        cert.replaceFile(file.fileId(), file.contentType(), file.bytes());
        FileReplacedEvent event = oldFileId == null ? null : new FileReplacedEvent(UUID.randomUUID(), oldFileId,
                file.fileId(), UploadFilePort.ENTITY_CERTIFICATE, certificateId, actor.userId(), clock.instant());
        BusinessCertificate saved;
        try {
            saved = certificateRepository.saveFileReplacement(cert, oldFileId, oldFilePath, event);
        } catch (RuntimeException e) {
            deleteQuietly(file.fileId());
            throw e;
        }
        if (oldFilePath != null) {
            try {
                fileStorage.delete(oldFilePath);   // giấy cũ trên object storage: không qua upload-service
            } catch (RuntimeException e) {
                log.log(System.Logger.Level.WARNING, "Chưa xoá được file cũ " + oldFilePath + ": " + e.getMessage());
            }
        }
        auditLog.append(BusinessAuditLog.append(actor.businessProfileId(),
                BusinessAuditLog.ENTITY_CERTIFICATE, saved.getId(),
                BusinessAuditEventType.CERTIFICATE_FILE_REPLACED, oldStatus, saved.getStatus(),
                actor.userId(),
                BusinessAuditLog.json("fileType", saved.getFileType()),
                clock.instant()));
        return saved;
    }

    private void deleteQuietly(UUID fileId) {
        try {
            uploadFiles.delete(fileId);
        } catch (RuntimeException e) {
            log.log(System.Logger.Level.WARNING, "Chưa xoá được file " + fileId + " trên upload-service: "
                    + e.getMessage());
        }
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

    /** "Image/JPEG; charset=x" → "image/jpeg". */
    private static String normalizeContentType(String contentType) {
        int semicolon = contentType.indexOf(';');
        String base = semicolon >= 0 ? contentType.substring(0, semicolon) : contentType;
        return base.trim().toLowerCase(Locale.ROOT);
    }

    private static void requireAllowedType(String contentType, String safeFilename) {
        Set<String> extensions = ALLOWED_TYPES.get(contentType);
        int dot = safeFilename.lastIndexOf('.');
        String extension = dot >= 0 ? safeFilename.substring(dot + 1) : "";
        if (extensions == null || !extensions.contains(extension)) {
            throw new IllegalArgumentException("Chỉ nhận file PDF, JPG, PNG hoặc WEBP");
        }
    }

    /**
     * Đổi tên file bất kỳ sang tên an toàn — lowercase, không path separator, tối đa
     * {@value #MAX_FILENAME_LENGTH} ký tự (cắt phần tên, giữ đuôi) để không vượt giới hạn
     * tên file của filesystem (255 byte) hay cột file_path varchar(500).
     */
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
        if (sanitized.length() > MAX_FILENAME_LENGTH) {
            int dot = sanitized.lastIndexOf('.');
            String extension = dot > 0 && sanitized.length() - dot <= 10 ? sanitized.substring(dot) : "";
            sanitized = sanitized.substring(0, MAX_FILENAME_LENGTH - extension.length()) + extension;
        }
        return sanitized;
    }
}
