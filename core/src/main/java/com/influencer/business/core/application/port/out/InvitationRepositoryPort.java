package com.influencer.business.core.application.port.out;

import com.influencer.business.core.domain.model.BusinessInvitation;

import java.util.UUID;

/** Outbound: lưu lời mời KOC (adapter JPA ở infra). */
public interface InvitationRepositoryPort {

    BusinessInvitation save(BusinessInvitation invitation);

    boolean existsByBusinessProfileIdAndKocId(UUID businessProfileId, UUID kocId);
}
