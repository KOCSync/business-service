package com.influencer.business.api.web.dto;

import com.influencer.business.core.domain.model.BusinessReviewStatus;

import java.util.UUID;

public record BusinessReviewStatusResponse(UUID businessId, BusinessReviewStatus reviewStatus) {
}
