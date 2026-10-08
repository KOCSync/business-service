package com.influencer.business.api.web.dto;

import com.influencer.business.core.domain.model.BusinessCertificate;

import java.time.Instant;
import java.util.UUID;

/** Response KHÔNG kèm byte file — client chỉ cần metadata + trạng thái duyệt. */
public record CertificateResponse(UUID id, String name, String fileType, String status,
                                  Instant submittedAt, Instant reviewedAt, String reviewNotes) {

    public static CertificateResponse from(BusinessCertificate certificate) {
        return new CertificateResponse(certificate.getId(), certificate.getName(),
                certificate.getFileType(), certificate.getStatus(),
                certificate.getSubmittedAt(), certificate.getReviewedAt(),
                certificate.getReviewNotes());
    }
}
