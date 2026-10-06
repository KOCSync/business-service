package com.influencer.business.api.web;

import com.influencer.business.api.security.TokenClaims;
import com.influencer.business.api.web.dto.InvitationDtos.CreateInvitationRequest;
import com.influencer.business.api.web.dto.InvitationDtos.InvitationResponse;
import com.influencer.business.core.application.port.in.Actor;
import com.influencer.business.core.application.port.in.ManageInvitationUseCase;
import com.influencer.business.core.domain.model.UserRole;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Invite KOC — gate BR-0.1: 403 nếu {@code kycStatus != APPROVED}.
 */
@RestController
@RequestMapping("/api/v1/businesses")
public class InvitationController {

    private final ManageInvitationUseCase inviteUseCase;

    public InvitationController(ManageInvitationUseCase inviteUseCase) {
        this.inviteUseCase = inviteUseCase;
    }

    @PostMapping("/invitations")
    @PreAuthorize("hasAnyRole('BUSINESS', 'ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public InvitationResponse invite(@Valid @RequestBody CreateInvitationRequest request,
                                     @AuthenticationPrincipal Jwt jwt) {
        return InvitationResponse.from(inviteUseCase.invite(toActor(jwt), request.kocId()));
    }

    /** Dựng Actor từ JWT do identity-service cấp (tenant boundary BR-8.3). */
    private static Actor toActor(Jwt jwt) {
        UUID userId = UUID.fromString(jwt.getSubject());
        UserRole role = UserRole.fromCode(jwt.getClaimAsString(TokenClaims.ROLE));
        String businessProfileId = jwt.getClaimAsString(TokenClaims.BUSINESS_PROFILE_ID);
        UUID tenant = businessProfileId != null ? UUID.fromString(businessProfileId) : null;
        return new Actor(userId, role, tenant);
    }
}
