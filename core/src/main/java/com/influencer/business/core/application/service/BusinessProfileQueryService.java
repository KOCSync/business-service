package com.influencer.business.core.application.service;

import com.influencer.business.core.application.port.in.Actor;
import com.influencer.business.core.application.port.in.GetBusinessProfileQuery;
import com.influencer.business.core.application.port.out.BusinessProfileRepositoryPort;
import com.influencer.business.core.domain.exception.BusinessProfileNotFoundException;
import com.influencer.business.core.domain.exception.OperationNotPermittedException;
import com.influencer.business.core.domain.model.BusinessProfile;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

public class BusinessProfileQueryService implements GetBusinessProfileQuery {

    private final BusinessProfileRepositoryPort repository;

    public BusinessProfileQueryService(BusinessProfileRepositoryPort repository) {
        this.repository = Objects.requireNonNull(repository, "repository");
    }

    @Override
    public BusinessProfile getById(UUID id) {
        return load(id);
    }

    @Override
    public BusinessProfile getByCode(String code) {
        return repository.findByCode(code)
                .orElseThrow(() -> new RuntimeException("Business profile not found for code: " + code));
    }

    @Override
    public List<BusinessProfile> getAll() {
        return repository.findAll();
    }

    @Override
    public BusinessProfile getMine(Actor actor) {
        if (actor == null || actor.businessProfileId() == null) {
            throw new OperationNotPermittedException(
                    "Chưa có hồ sơ công ty — tạo hồ sơ (POST /api/v1/businesses), hệ thống tự liên kết vào tài khoản");
        }
        return load(actor.businessProfileId());
    }

    private BusinessProfile load(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new BusinessProfileNotFoundException(id));
    }
}
