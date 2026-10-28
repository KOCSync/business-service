package com.influencer.business.core.application.service;

import com.influencer.business.core.application.port.in.Actor;
import com.influencer.business.core.application.port.in.ManageBusinessProfileUseCase;
import com.influencer.business.core.application.port.out.BusinessAuditLogPort;
import com.influencer.business.core.application.port.out.BusinessProfileRepositoryPort;
import com.influencer.business.core.application.port.out.IdentityLinkPort;
import com.influencer.business.core.domain.exception.BusinessProfileNotFoundException;
import com.influencer.business.core.domain.exception.OperationNotPermittedException;
import com.influencer.business.core.domain.exception.TaxCodeAlreadyUsedException;
import com.influencer.business.core.domain.model.BusinessAuditEventType;
import com.influencer.business.core.domain.model.BusinessAuditLog;
import com.influencer.business.core.domain.model.BusinessProfile;
import com.influencer.business.core.domain.model.UserRole;

import java.time.Clock;
import java.util.Objects;
import java.util.UUID;

public class BusinessProfileManagementService implements ManageBusinessProfileUseCase {

    private final BusinessProfileRepositoryPort repository;
    private final IdentityLinkPort identityLinkPort;
    private final BusinessAuditLogPort auditLog;
    private final Clock clock;

    public BusinessProfileManagementService(BusinessProfileRepositoryPort repository,
                                            IdentityLinkPort identityLinkPort,
                                            BusinessAuditLogPort auditLog,
                                            Clock clock) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.identityLinkPort = Objects.requireNonNull(identityLinkPort, "identityLinkPort");
        this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public BusinessProfile create(Actor actor, CreateCommand command) {
        assertTaxCodeUnique(command.taxCode(), null);
        BusinessProfile profile = BusinessProfile.create(
                command.companyName(), command.taxCode(), command.industry(), command.address(),
                clock.instant());
        BusinessProfile saved = repository.save(profile);

        UUID actorId = actor == null ? null : actor.userId();
        if (actorId != null) {
            auditLog.append(BusinessAuditLog.append(saved.getId(),
                    BusinessAuditLog.ENTITY_PROFILE, saved.getId(),
                    BusinessAuditEventType.PROFILE_CREATED, null, null, actorId,
                    BusinessAuditLog.json("companyName", saved.getCompanyName(),
                            "industry", saved.getIndustry()),
                    clock.instant()));
        }

        // BUSINESS chưa link thì tự link luôn — khỏi copy UUID đi link tay.
        // Fail-closed: link lỗi thì xóa bù hồ sơ vừa tạo, không để mồ côi.
        if (actor != null && actor.role() == UserRole.BUSINESS && actor.businessProfileId() == null) {
            try {
                identityLinkPort.linkCaller(actor.userId(), saved.getId());
            } catch (RuntimeException e) {
                repository.deleteById(saved.getId());
                throw e;
            }
        }
        return saved;
    }

    @Override
    public BusinessProfile update(Actor actor, UUID profileId, UpdateCommand command) {
        assertCanManage(actor, profileId);
        BusinessProfile profile = repository.findById(profileId)
                .orElseThrow(() -> new BusinessProfileNotFoundException(profileId));
        assertTaxCodeUnique(command.taxCode(), profileId);
        profile.applyPatch(command.companyName(), command.taxCode(),
                command.industry(), command.address(), clock.instant());
        BusinessProfile saved = repository.save(profile);
        UUID actorId = actor == null ? null : actor.userId();
        auditLog.append(BusinessAuditLog.append(saved.getId(),
                BusinessAuditLog.ENTITY_PROFILE, saved.getId(),
                BusinessAuditEventType.PROFILE_UPDATED, null, null, actorId,
                BusinessAuditLog.json("companyName", saved.getCompanyName()),
                clock.instant()));
        return saved;
    }

    @Override
    public BusinessProfile updateMine(Actor actor, UpdateCommand command) {
        if (actor == null || actor.businessProfileId() == null) {
            throw new OperationNotPermittedException(
                    "Tài khoản chưa liên kết doanh nghiệp — tạo hồ sơ trước khi sửa");
        }
        return update(actor, actor.businessProfileId(), command);
    }

    @Override
    public void delete(UUID profileId) {
        if (!repository.existsById(profileId)) {
            throw new BusinessProfileNotFoundException(profileId);
        }
        repository.deleteById(profileId);
        auditLog.append(BusinessAuditLog.append(profileId,
                BusinessAuditLog.ENTITY_PROFILE, profileId,
                BusinessAuditEventType.PROFILE_DELETED, null, null, null,
                null, clock.instant()));
    }

    /**
     * F4: mã số thuế định danh doanh nghiệp — không cho 2 hồ sơ trùng.
     * Chuẩn hóa như domain (trim, rỗng = null); bỏ qua khi là chính nó (update).
     */
    private void assertTaxCodeUnique(String taxCode, UUID selfId) {
        if (taxCode == null) {
            return;
        }
        String normalized = taxCode.trim();
        if (normalized.isEmpty()) {
            return;
        }
        repository.findByTaxCode(normalized)
                .filter(existing -> !existing.getId().equals(selfId))
                .ifPresent(existing -> {
                    throw new TaxCodeAlreadyUsedException(normalized);
                });
    }

    /** BUSINESS chỉ được động vào đúng hồ sơ của mình (tenant boundary BR-8.3). */
    private void assertCanManage(Actor actor, UUID profileId) {
        if (actor == null || actor.role() != UserRole.BUSINESS) {
            return;
        }
        if (actor.businessProfileId() == null) {
            throw new OperationNotPermittedException(
                    "Tài khoản chưa liên kết doanh nghiệp — tạo hồ sơ trước khi sửa");
        }
        if (!actor.businessProfileId().equals(profileId)) {
            throw new OperationNotPermittedException("Không có quyền chỉnh sửa hồ sơ doanh nghiệp khác");
        }
    }
}
