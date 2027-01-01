package com.influencer.business.core.application.service;

import com.influencer.business.core.application.port.in.Actor;
import com.influencer.business.core.application.port.in.ManageCertificateUseCase;
import com.influencer.business.core.application.port.out.BusinessAuditLogPort;
import com.influencer.business.core.application.port.out.CertificateRepositoryPort;
import com.influencer.business.core.application.port.out.UploadFilePort;
import com.influencer.business.core.domain.event.FileReplacedEvent;
import com.influencer.business.core.domain.exception.CertificateNotFoundException;
import com.influencer.business.core.domain.exception.OperationNotPermittedException;
import com.influencer.business.core.domain.model.BusinessAuditEventType;
import com.influencer.business.core.domain.model.BusinessAuditLog;
import com.influencer.business.core.domain.model.BusinessCertificate;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Nộp / xem giấy chứng nhận — doanh nghiệp phải có ít nhất 1 giấy
 * APPROVED ("viewable") trước khi được mời KOC quảng bá sản phẩm.
 *
 * <p>SEC-8/BR-8.4: file nằm trên upload-service (Cloudinary) — DB chỉ giữ metadata + fileId.
 * Kiểm loại/dung lượng file do upload-service làm theo purpose BUSINESS_CERTIFICATE.</p>
 */
public class CertificateService implements ManageCertificateUseCase {

    private final CertificateRepositoryPort certificateRepository;
    private final BusinessAuditLogPort auditLog;
    private final Clock clock;
    private final UploadFilePort uploadFiles;
    private static final System.Logger log = System.getLogger(CertificateService.class.getName());

    public CertificateService(CertificateRepositoryPort certificateRepository,
                              BusinessAuditLogPort auditLog,
                              Clock clock,
                              UploadFilePort uploadFiles) {
        this.certificateRepository = Objects.requireNonNull(certificateRepository, "certificateRepository");
        this.uploadFiles = Objects.requireNonNull(uploadFiles, "uploadFiles");
        this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
        this.clock = Objects.requireNonNull(clock, "clock");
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

    /** Tenant boundary BR-8.3 — chưa link doanh nghiệp thì không thao tác được. */
    private static void requireProfile(Actor actor) {
        if (actor == null || actor.businessProfileId() == null) {
            throw new OperationNotPermittedException(
                    "Tài khoản chưa liên kết doanh nghiệp - tạo hồ sơ trước khi dùng");
        }
    }
}
