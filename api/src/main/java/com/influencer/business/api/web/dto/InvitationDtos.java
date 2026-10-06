package com.influencer.business.api.web.dto;

import com.influencer.business.core.domain.model.BusinessInvitation;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.UUID;

public final class InvitationDtos {

    private InvitationDtos() {
    }

    public record CreateInvitationRequest(@NotNull UUID kocId) {
    }

    public record InvitationResponse(UUID id, UUID businessProfileId, UUID kocId,
                                     String status, Instant createdAt) {
        public static InvitationResponse from(BusinessInvitation invitation) {
            return new InvitationResponse(
                    invitation.getId(),
                    invitation.getBusinessProfileId(),
                    invitation.getKocId(),
                    invitation.getStatus(),
                    invitation.getCreatedAt());
        }
    }
}
