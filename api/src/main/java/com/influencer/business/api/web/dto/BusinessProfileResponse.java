package com.influencer.business.api.web.dto;

import com.influencer.business.core.domain.model.BusinessProfile;

import java.time.Instant;
import java.util.UUID;
import com.influencer.business.core.domain.model.BusinessReviewStatus;

public record BusinessProfileResponse(
        UUID id,
        String code,
        String companyName,
        String taxCode,
        String industry,
        String address,
        BusinessReviewStatus reviewStatus,
        String rejectionReason,
        UUID reviewedBy,
        Instant reviewedAt,
        Instant createdAt,
        Instant updatedAt) {

    public static BusinessProfileResponse from(BusinessProfile domain) {
        return new BusinessProfileResponse(
                domain.getId(),
                domain.getCode(),
                domain.getCompanyName(),
                domain.getTaxCode(),
                domain.getIndustry(),
                domain.getAddress(),
                domain.getReviewStatus(),
                domain.getRejectionReason(),
                domain.getReviewedBy(),
                domain.getReviewedAt(),
                domain.getCreatedAt(),
                domain.getUpdatedAt());
    }
}
