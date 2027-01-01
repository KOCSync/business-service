package com.influencer.business.api.web;

import com.influencer.business.api.security.JwtSubjects;
import com.influencer.business.api.security.TokenClaims;
import com.influencer.business.api.web.dto.CertificateFromUploadRequest;
import com.influencer.business.api.web.dto.CertificateResponse;
import com.influencer.business.api.web.dto.ReplaceCertificateFileRequest;
import com.influencer.business.api.web.dto.ReviewCertificateRequest;
import com.influencer.business.core.application.port.in.Actor;
import com.influencer.business.core.application.port.in.ManageCertificateUseCase;
import com.influencer.business.core.application.port.in.ReviewCertificateUseCase;
import com.influencer.business.core.application.port.out.UploadFilePort;
import com.influencer.business.core.domain.model.BusinessCertificate;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

/**
 * Giấy chứng nhận doanh nghiệp — BUSINESS nộp file đã tải lên upload-service (Cloudinary),
 * ADMIN duyệt APPROVED/REJECTED. Gate "viewable": cần ≥1 APPROVED để
 * được phép mời KOC quảng bá sản phẩm.
 *
 * <p>SEC-8/BR-8.4: service không lưu file; DB chỉ giữ metadata + fileId, link xem là
 * URL đã ký (5 phút) do upload-service cấp.</p>
 */
@RestController
@RequestMapping("/api/v1/businesses/certificates")
public class CertificateController {

    private static final Duration SIGNED_URL_TTL = Duration.ofMinutes(5);

    private final ManageCertificateUseCase manageUseCase;
    private final ReviewCertificateUseCase reviewUseCase;
    private final UploadFilePort uploadFiles;
    private final Clock clock;

    public CertificateController(ManageCertificateUseCase manageUseCase,
                                 ReviewCertificateUseCase reviewUseCase,
                                 UploadFilePort uploadFiles,
                                 Clock clock) {
        this.manageUseCase = manageUseCase;
        this.reviewUseCase = reviewUseCase;
        this.uploadFiles = uploadFiles;
        this.clock = clock;
    }

    /** Nộp giấy bằng file đã upload thẳng lên Cloudinary qua upload-service (sign → upload → complete). */
    @PostMapping("/from-upload")
    @PreAuthorize("hasAnyRole('BUSINESS', 'ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public CertificateResponse submitFromUpload(@Valid @RequestBody CertificateFromUploadRequest request,
                                                @AuthenticationPrincipal Jwt jwt) {
        BusinessCertificate cert = manageUseCase.submitFromUpload(toActor(jwt),
                new ManageCertificateUseCase.FromUploadCommand(request.name(), request.fileId()));
        return CertificateResponse.from(cert, fileUrl(cert));
    }

    /**
     * Thay file giấy (chưa duyệt / bị từ chối) bằng file mới trên upload-service → giấy quay về PENDING.
     * File cũ bị xoá (Cloudinary qua event upload.file-replaced).
     */
    @PutMapping("/{id}/file")
    @PreAuthorize("hasAnyRole('BUSINESS', 'ADMIN')")
    public CertificateResponse replaceFile(@PathVariable UUID id,
                                           @Valid @RequestBody ReplaceCertificateFileRequest request,
                                           @AuthenticationPrincipal Jwt jwt) {
        BusinessCertificate cert = manageUseCase.replaceFile(toActor(jwt), id, request.fileId());
        return CertificateResponse.from(cert, fileUrl(cert));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('BUSINESS', 'ADMIN')")
    public List<CertificateResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return manageUseCase.listMine(toActor(jwt)).stream()
                .map(cert -> CertificateResponse.from(cert, fileUrl(cert)))
                .toList();
    }

    /** "Đã có giấy chứng nhận được duyệt chưa?" — gate trước khi invite KOC. */
    @GetMapping("/approved")
    @PreAuthorize("hasAnyRole('BUSINESS', 'ADMIN')")
    public boolean hasApproved(@AuthenticationPrincipal Jwt jwt) {
        return manageUseCase.hasApprovedCertificate(toActor(jwt));
    }

    /** Admin / Moderator xem giấy của một doanh nghiệp để duyệt (kèm link tải đã ký, hạn 5 phút). */
    @GetMapping("/business/{businessId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    public List<CertificateResponse> listByBusiness(@PathVariable UUID businessId) {
        return manageUseCase.listByBusiness(businessId).stream()
                .map(cert -> CertificateResponse.from(cert, fileUrl(cert)))
                .toList();
    }

    @PutMapping("/{id}/review")
    @PreAuthorize("hasRole('ADMIN')")
    public CertificateResponse review(@PathVariable UUID id,
                                      @Valid @RequestBody ReviewCertificateRequest request,
                                      @AuthenticationPrincipal Jwt jwt) {
        // Review không touch file — chỉ đổi status.
        // Trả về signed URL cho file.
        var cert = reviewUseCase.review(toActor(jwt), id,
                request.status(), request.notes(), clock.instant());
        return CertificateResponse.from(cert, fileUrl(cert));
    }

    /** Link đã ký (hạn 5 phút) của file trên upload-service — null nếu giấy không có fileId hoặc upload-service lỗi. */
    private String fileUrl(BusinessCertificate certificate) {
        if (certificate.getFileId() == null) {
            return null;
        }
        try {
            return uploadFiles.signedUrl(certificate.getFileId(), SIGNED_URL_TTL);
        } catch (RuntimeException e) {
            return null;   // upload-service lỗi: vẫn trả danh sách, chỉ thiếu link
        }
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
