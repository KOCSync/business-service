package com.influencer.business.core.application.port.out;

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
}
