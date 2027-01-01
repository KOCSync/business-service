package com.influencer.business.api.web;

import com.influencer.business.api.security.JwtSubjects;
import com.influencer.business.api.security.TokenClaims;
import com.influencer.business.api.web.dto.BusinessProfileResponse;
import com.influencer.business.api.web.dto.RejectBusinessProfileRequest;
import com.influencer.business.core.application.port.in.Actor;
import com.influencer.business.core.application.port.in.ManageBusinessProfileUseCase;
import com.influencer.business.core.domain.model.UserRole;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/businesses")
@PreAuthorize("hasRole('ADMIN')")
public class AdminBusinessReviewController {

    private final ManageBusinessProfileUseCase manageUseCase;

    public AdminBusinessReviewController(ManageBusinessProfileUseCase manageUseCase) {
        this.manageUseCase = manageUseCase;
    }

    @PostMapping("/{id}/approve")
    public BusinessProfileResponse approve(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return BusinessProfileResponse.from(manageUseCase.approve(toAdmin(jwt), id));
    }

    @PostMapping("/{id}/reject")
    public BusinessProfileResponse reject(@PathVariable UUID id,
                                          @Valid @RequestBody RejectBusinessProfileRequest request,
                                          @AuthenticationPrincipal Jwt jwt) {
        return BusinessProfileResponse.from(manageUseCase.reject(toAdmin(jwt), id, request.reason()));
    }

    private static Actor toAdmin(Jwt jwt) {
        return new Actor(JwtSubjects.userId(jwt),
                UserRole.fromCode(jwt.getClaimAsString(TokenClaims.ROLE)), null);
    }
}
