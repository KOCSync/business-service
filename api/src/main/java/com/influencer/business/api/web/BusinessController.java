package com.influencer.business.api.web;

import com.influencer.business.api.security.JwtSubjects;
import com.influencer.business.api.security.TokenClaims;
import com.influencer.business.api.web.dto.BusinessProfileResponse;
import com.influencer.business.api.web.dto.CreateBusinessProfileRequest;
import com.influencer.business.api.web.dto.UpdateBusinessProfileRequest;
import com.influencer.business.core.application.port.in.Actor;
import com.influencer.business.core.application.port.in.GetBusinessProfileQuery;
import com.influencer.business.core.application.port.in.ManageBusinessProfileUseCase;
import com.influencer.business.core.domain.model.UserRole;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/businesses")
public class BusinessController {

    private final ManageBusinessProfileUseCase manageUseCase;
    private final GetBusinessProfileQuery getQuery;

    public BusinessController(ManageBusinessProfileUseCase manageUseCase, GetBusinessProfileQuery getQuery) {
        this.manageUseCase = manageUseCase;
        this.getQuery = getQuery;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('BUSINESS', 'ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public BusinessProfileResponse create(@Valid @RequestBody CreateBusinessProfileRequest request,
                                          @AuthenticationPrincipal Jwt jwt) {
        // F15: bắt owner từ JWT (sub + email) ngay lúc tạo — phục vụ email duyệt hồ sơ.
        return BusinessProfileResponse.from(manageUseCase.create(toActor(jwt),
                request.toCommand(JwtSubjects.userId(jwt),
                        jwt.getClaimAsString(TokenClaims.EMAIL))));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    public List<BusinessProfileResponse> getAll(@RequestParam(required = false) String code) {
        if (code != null) {
            return List.of(getQuery.getByCode(code)).stream().map(BusinessProfileResponse::from).toList();
        }
        return getQuery.getAll().stream().map(BusinessProfileResponse::from).toList();
    }

    @GetMapping("/mine")
    @PreAuthorize("hasAnyRole('BUSINESS', 'ADMIN')")
    public BusinessProfileResponse getMine(@AuthenticationPrincipal Jwt jwt) {
        return BusinessProfileResponse.from(getQuery.getMine(toActor(jwt)));
    }

    /** Sửa hồ sơ của mình — BUSINESS bị chặn (403) khi hồ sơ đã APPROVED. */
    @PutMapping("/mine")
    @PreAuthorize("hasAnyRole('BUSINESS', 'ADMIN')")
    public BusinessProfileResponse updateMine(@Valid @RequestBody UpdateBusinessProfileRequest request,
                                              @AuthenticationPrincipal Jwt jwt) {
        return BusinessProfileResponse.from(manageUseCase.updateMine(toActor(jwt), request.toCommand()));
    }

    /** Gửi lại hồ sơ REJECTED của mình → PENDING (xoá reason/reviewer). */
    @PostMapping("/mine/submit")
    @PreAuthorize("hasAnyRole('BUSINESS', 'ADMIN')")
    public BusinessProfileResponse submitMine(@AuthenticationPrincipal Jwt jwt) {
        return BusinessProfileResponse.from(manageUseCase.submitMine(toActor(jwt)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    public BusinessProfileResponse getById(@PathVariable UUID id) {
        return BusinessProfileResponse.from(getQuery.getById(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public BusinessProfileResponse updateById(@PathVariable UUID id,
                                              @Valid @RequestBody UpdateBusinessProfileRequest request,
                                              @AuthenticationPrincipal Jwt jwt) {
        return BusinessProfileResponse.from(manageUseCase.update(toActor(jwt), id, request.toCommand()));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        manageUseCase.delete(id);
    }

    /** Dựng Actor từ JWT do identity-service cấp (tenant boundary BR-8.3). */
    private static Actor toActor(Jwt jwt) {
        UUID userId = JwtSubjects.userId(jwt);
        UserRole role = UserRole.fromCode(jwt.getClaimAsString(TokenClaims.ROLE));
        String businessProfileId = jwt.getClaimAsString(TokenClaims.BUSINESS_PROFILE_ID);
        UUID tenant = businessProfileId != null ? UUID.fromString(businessProfileId) : null;
        return new Actor(userId, role, tenant);
    }
}
