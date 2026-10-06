package com.influencer.business.infra.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface InvitationJpaRepository extends JpaRepository<InvitationJpaEntity, UUID> {

    boolean existsByBusinessProfileIdAndKocId(UUID businessProfileId, UUID kocId);
}
