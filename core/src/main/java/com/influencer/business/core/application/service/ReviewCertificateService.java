package com.influencer.business.core.application.service;

import com.influencer.business.core.application.port.in.Actor;
import com.influencer.business.core.application.port.in.ReviewCertificateUseCase;
import com.influencer.business.core.application.port.out.BusinessAuditLogPort;
import com.influencer.business.core.application.port.out.CertificateRepositoryPort;
import com.influencer.business.core.domain.exception.CertificateNotFoundException;
import com.influencer.business.core.domain.model.BusinessAuditEventType;
import com.influencer.business.core.domain.model.BusinessAuditLog;
import com.influencer.business.core.domain.model.BusinessCertificate;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** ADMIN duyệt giấy chứng nhận — core chỉ lo nghiệp vụ; quyền ở @PreAuthorize. */
public class ReviewCertificateService implements ReviewCertificateUseCase {

    private final CertificateRepositoryPort certificateRepository;
    private final BusinessAuditLogPort auditLog;

    public ReviewCertificateService(CertificateRepositoryPort certificateRepository,
                                    BusinessAuditLogPort auditLog) {
        this.certificateRepository = Objects.requireNonNull(certificateRepository, "certificateRepository");
        this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
    }

    @Override
    public BusinessCertificate review(Actor actor, UUID certificateId, String status,
                                      String notes, Instant now) {
        BusinessCertificate certificate = certificateRepository.findById(certificateId)
                .orElseThrow(() -> new CertificateNotFoundException("Không tìm thấy giấy chứng nhận"));
        String statusFrom = certificate.getStatus();
        certificate.review(status, notes, now);
        BusinessCertificate saved = certificateRepository.save(certificate);
        auditLog.append(BusinessAuditLog.append(certificate.getBusinessProfileId(),
                BusinessAuditLog.ENTITY_CERTIFICATE, saved.getId(),
                BusinessAuditEventType.CERTIFICATE_REVIEWED, statusFrom, saved.getStatus(),
                actor == null ? null : actor.userId(),
                BusinessAuditLog.json("name", saved.getName(), "statusTo", status),
                now));
        return saved;
    }
}
