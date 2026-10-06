package com.influencer.business.core.application.port.in;

import com.influencer.business.core.domain.model.BusinessInvitation;

import java.util.UUID;

/** Invite KOC vào doanh nghiệp — gate BR-0.1: chỉ KOC có kycStatus=APPROVED. */
public interface ManageInvitationUseCase {

    BusinessInvitation invite(Actor actor, UUID kocId);
}
