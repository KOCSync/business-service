package com.influencer.business.api.web.dto;

import com.influencer.business.core.domain.model.BusinessProfile;

import java.time.Instant;
import java.util.UUID;

public record BusinessProfileResponse(
        UUID id,
        String companyName,
        String taxCode,
        String industry,
        String address,
        Instant createdAt,
        Instant updatedAt) {

    public static BusinessProfileResponse from(BusinessProfile domain) {
        return new BusinessProfileResponse(
                domain.getId(),
                domain.getCompanyName(),
                domain.getTaxCode(),
                domain.getIndustry(),
                domain.getAddress(),
                domain.getCreatedAt(),
                domain.getUpdatedAt());
    }
}
