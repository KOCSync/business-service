package com.influencer.business.core.application.port.out;

import com.influencer.business.core.domain.event.FileReplacedEvent;
import com.influencer.business.core.domain.model.BusinessCertificate;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence business_certificates. */
public interface CertificateRepositoryPort {

    BusinessCertificate save(BusinessCertificate certificate);

    Optional<BusinessCertificate> findById(UUID id);

    List<BusinessCertificate> findByBusinessProfileId(UUID businessProfileId);

    boolean existsApprovedByBusinessProfileId(UUID businessProfileId);

    /**
     * Ghi đè file trong 1 transaction: khoá dòng, kiểm dòng vẫn đang trỏ {@code previousFileId} /
     * {@code previousFilePath} và chưa APPROVED (không thì ReviewStateConflictException), lưu giấy,
     * ghi outbox {@code event} (null khi file cũ không nằm trên upload-service).
     */
    BusinessCertificate saveFileReplacement(BusinessCertificate updated, UUID previousFileId,
                                            String previousFilePath, FileReplacedEvent event);
}
