package com.influencer.business.infra.persistence;

import com.influencer.business.core.application.port.out.InvitationRepositoryPort;
import com.influencer.business.core.domain.exception.DomainRuleViolationException;
import com.influencer.business.core.domain.model.BusinessInvitation;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class InvitationPersistenceAdapter implements InvitationRepositoryPort {

    private final InvitationJpaRepository repository;

    public InvitationPersistenceAdapter(InvitationJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public BusinessInvitation save(BusinessInvitation invitation) {
        try {
            return repository.save(InvitationJpaEntity.from(invitation)).toDomain();
        } catch (DataIntegrityViolationException e) {
            // Unique (business_profile_id, koc_id) chặn race TOCTOU — 2 request
            // dong thoi pass check existsBy -> 422 nhu loi invite trung.
            throw new DomainRuleViolationException("Đã invite KOC này rồi");
        }
    }

    @Override
    public boolean existsByBusinessProfileIdAndKocId(UUID businessProfileId, UUID kocId) {
        return repository.existsByBusinessProfileIdAndKocId(businessProfileId, kocId);
    }
}
