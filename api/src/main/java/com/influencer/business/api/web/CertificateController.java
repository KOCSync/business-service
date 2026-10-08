package com.influencer.business.api.web;

import com.influencer.business.api.security.TokenClaims;
import com.influencer.business.api.web.dto.CertificateResponse;
import com.influencer.business.api.web.dto.ReviewCertificateRequest;
import com.influencer.business.core.application.port.in.Actor;
import com.influencer.business.core.application.port.in.ManageCertificateUseCase;
import com.influencer.business.core.application.port.in.ReviewCertificateUseCase;
import com.influencer.business.core.domain.model.UserRole;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

/**
 * Giấy chứng nhận doanh nghiệp — BUSINESS upload (multipart, ≤5MB),
 * ADMIN duyệt APPROVED/REJECTED. Gate "viewable": cần ≥1 APPROVED để
 * được phép mời KOC quảng bá sản phẩm.
 */
@RestController
@RequestMapping("/api/v1/businesses/certificates")
public class CertificateController {

    private final ManageCertificateUseCase manageUseCase;
    private final ReviewCertificateUseCase reviewUseCase;
    private final Clock clock;

    public CertificateController(ManageCertificateUseCase manageUseCase,
                                 ReviewCertificateUseCase reviewUseCase,
                                 Clock clock) {
        this.manageUseCase = manageUseCase;
        this.reviewUseCase = reviewUseCase;
        this.clock = clock;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('BUSINESS', 'ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public CertificateResponse upload(@RequestParam("name") String name,
                                      @RequestParam("file") MultipartFile file,
                                      @AuthenticationPrincipal Jwt jwt) throws IOException {
        String contentType = file.getContentType() != null ? file.getContentType()
                : "application/octet-stream";
        return CertificateResponse.from(manageUseCase.upload(toActor(jwt),
                new ManageCertificateUseCase.UploadCommand(name, contentType, file.getBytes())));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('BUSINESS', 'ADMIN')")
    public List<CertificateResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return manageUseCase.listMine(toActor(jwt)).stream()
                .map(CertificateResponse::from)
                .toList();
    }

    /** "Đã có giấy chứng nhận được duyệt chưa?" — gate trước khi invite KOC. */
    @GetMapping("/approved")
    @PreAuthorize("hasAnyRole('BUSINESS', 'ADMIN')")
    public boolean hasApproved(@AuthenticationPrincipal Jwt jwt) {
        return manageUseCase.hasApprovedCertificate(toActor(jwt));
    }

    @PutMapping("/{id}/review")
    @PreAuthorize("hasRole('ADMIN')")
    public CertificateResponse review(@PathVariable UUID id,
                                      @Valid @RequestBody ReviewCertificateRequest request,
                                      @AuthenticationPrincipal Jwt jwt) {
        return CertificateResponse.from(reviewUseCase.review(toActor(jwt), id,
                request.status(), request.notes(), clock.instant()));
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
