package com.influencer.business.core.application.service;

import com.influencer.business.core.application.port.in.Actor;
import com.influencer.business.core.application.port.in.ReviewCertificateUseCase;
import com.influencer.business.core.application.port.out.CertificateRepositoryPort;
import com.influencer.business.core.domain.exception.CertificateNotFoundException;
import com.influencer.business.core.domain.model.BusinessCertificate;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** ADMIN duyệt giấy chứng nhận — core chỉ lo nghiệp vụ; quyền ở @PreAuthorize. */
public class ReviewCertificateService implements ReviewCertificateUseCase {

    private final CertificateRepositoryPort certificateRepository;

    public ReviewCertificateService(CertificateRepositoryPort certificateRepository) {
        this.certificateRepository = Objects.requireNonNull(certificateRepository, "certificateRepository");
    }

    @Override
    public BusinessCertificate review(Actor actor, UUID certificateId, String status,
                                      String notes, Instant now) {
        BusinessCertificate certificate = certificateRepository.findById(certificateId)
                .orElseThrow(() -> new CertificateNotFoundException("Không tìm thấy giấy chứng nhận"));
        certificate.review(status, notes, now);
        return certificateRepository.save(certificate);
    }
}
