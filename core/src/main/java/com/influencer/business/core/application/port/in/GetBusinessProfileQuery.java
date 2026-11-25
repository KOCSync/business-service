package com.influencer.business.core.application.port.in;

import com.influencer.business.core.domain.model.BusinessProfile;

import java.util.List;
import java.util.UUID;

/** Đọc hồ sơ doanh nghiệp. */
public interface GetBusinessProfileQuery {

    BusinessProfile getById(UUID id);

    BusinessProfile getByCode(String code);

    List<BusinessProfile> getAll();

    /** Lấy hồ sơ của chính caller theo tenant trong JWT (BR-8.3). */
    BusinessProfile getMine(Actor actor);
}
