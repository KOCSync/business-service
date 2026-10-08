package com.influencer.business.infra.persistence;

import com.influencer.business.core.application.port.out.CertificateRepositoryPort;
import com.influencer.business.core.domain.model.BusinessCertificate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Outbound adapter: map domain ↔ JPA entity. Core không biết JPA.
 * Giống cấu trúc BusinessProfilePersistenceAdapter (@Transactional(readOnly = true) ở class).
 */
@Component
@Transactional(readOnly = true)
public class CertificateRepositoryAdapter implements CertificateRepositoryPort {

    private final CertificateJpaRepository repository;

    public CertificateRepositoryAdapter(CertificateJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public BusinessCertificate save(BusinessCertificate certificate) {
        return repository.save(CertificateJpaEntity.from(certificate)).toDomain();
    }

    @Override
    public Optional<BusinessCertificate> findById(UUID id) {
        return repository.findById(id).map(CertificateJpaEntity::toDomain);
    }

    @Override
    public List<BusinessCertificate> findByBusinessProfileId(UUID businessProfileId) {
        return repository.findByBusinessProfileIdOrderBySubmittedAtDesc(businessProfileId).stream()
                .map(CertificateJpaEntity::toDomain)
                .toList();
    }

    @Override
    public boolean existsApprovedByBusinessProfileId(UUID businessProfileId) {
        return repository.existsApprovedByBusinessProfileId(businessProfileId);
    }
}
