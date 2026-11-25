package com.influencer.business.core.application.service;

import com.influencer.business.core.application.port.in.Actor;
import com.influencer.business.core.application.port.in.ManageBusinessProfileUseCase;
import com.influencer.business.core.application.port.out.BusinessAuditLogPort;
import com.influencer.business.core.application.port.out.BusinessProfileRepositoryPort;
import com.influencer.business.core.application.port.out.CertificateRepositoryPort;
import com.influencer.business.core.application.port.out.DomainEventPublisher;
import com.influencer.business.core.application.port.out.IdentityLinkPort;
import com.influencer.business.core.domain.exception.DomainRuleViolationException;
import com.influencer.business.core.domain.exception.BusinessProfileNotFoundException;
import com.influencer.business.core.domain.exception.OperationNotPermittedException;
import com.influencer.business.core.domain.exception.TaxCodeAlreadyUsedException;
import com.influencer.business.core.domain.event.BusinessProfileApprovedEvent;
import com.influencer.business.core.domain.event.BusinessProfileRejectedEvent;
import com.influencer.business.core.domain.model.BusinessAuditEventType;
import com.influencer.business.core.domain.model.BusinessAuditLog;
import com.influencer.business.core.domain.model.BusinessCodeGenerator;
import com.influencer.business.core.domain.model.BusinessProfile;
import com.influencer.business.core.domain.model.BusinessReviewStatus;
import com.influencer.business.core.domain.model.UserRole;

import java.time.Clock;
import java.util.Objects;
import java.util.UUID;

public class BusinessProfileManagementService implements ManageBusinessProfileUseCase {

    private final BusinessProfileRepositoryPort repository;
    private final IdentityLinkPort identityLinkPort;
    private final BusinessAuditLogPort auditLog;
    private final DomainEventPublisher eventPublisher;
    private final Clock clock;
    private final CertificateRepositoryPort certificateRepository;

    public BusinessProfileManagementService(BusinessProfileRepositoryPort repository,
                                            IdentityLinkPort identityLinkPort,
                                            BusinessAuditLogPort auditLog,
                                            DomainEventPublisher eventPublisher,
                                            Clock clock,
                                            CertificateRepositoryPort certificateRepository) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.identityLinkPort = Objects.requireNonNull(identityLinkPort, "identityLinkPort");
        this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
        this.eventPublisher = Objects.requireNonNull(eventPublisher, "eventPublisher");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.certificateRepository = Objects.requireNonNull(certificateRepository, "certificateRepository");
    }

    @Override
    public BusinessProfile create(Actor actor, CreateCommand command) {
        assertTaxCodeUnique(command.taxCode(), null);
        BusinessProfile profile = BusinessProfile.create(
                BusinessCodeGenerator.generate(code -> repository.existsByCode(code)),
                command.companyName(), command.taxCode(), command.industry(), command.address(),
                command.ownerUserId(), command.ownerEmail(), clock.instant());
        BusinessProfile saved = repository.save(profile);

        UUID actorId = actor == null ? null : actor.userId();
        if (actorId != null) {
            auditLog.append(BusinessAuditLog.append(saved.getId(),
                    BusinessAuditLog.ENTITY_PROFILE, saved.getId(),
                    BusinessAuditEventType.PROFILE_CREATED, null, saved.getReviewStatus().name(), actorId,
                    BusinessAuditLog.json("companyName", saved.getCompanyName(),
                            "industry", saved.getIndustry()),
                    clock.instant()));
        }

        // BUSINESS tự đăng ký: chưa link, hoặc link trỏ tới hồ sơ không còn tồn tại (tài khoản cũ,
        // DB business bị tạo lại) thì tự link vào hồ sơ vừa tạo — không cần Admin.
        // Fail-closed: link lỗi thì xóa bù hồ sơ vừa tạo, không để mồ côi.
        if (actor != null && actor.role() == UserRole.BUSINESS
                && (actor.businessProfileId() == null || !repository.existsById(actor.businessProfileId()))) {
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
        assertAdmin(actor);
        BusinessProfile profile = repository.findById(profileId)
                .orElseThrow(() -> new BusinessProfileNotFoundException(profileId));
        assertTaxCodeUnique(command.taxCode(), profileId);
        profile.applyAdminPatch(command.companyName(), command.taxCode(),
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
        UUID tenantId = actor == null ? null : actor.businessProfileId();
        if (tenantId == null) {
            throw new BusinessProfileNotFoundException(null);
        }
        BusinessProfile profile = load(tenantId);
        if (actor.role() == UserRole.BUSINESS
                && profile.getReviewStatus() == BusinessReviewStatus.APPROVED) {
            throw new OperationNotPermittedException(
                    "Hồ sơ đã được duyệt — không thể tự sửa, liên hệ Admin để cập nhật");
        }
        assertTaxCodeUnique(command.taxCode(), tenantId);
        profile.applyAdminPatch(command.companyName(), command.taxCode(),
                command.industry(), command.address(), clock.instant());
        BusinessProfile saved = repository.save(profile);
        auditLog.append(BusinessAuditLog.append(saved.getId(),
                BusinessAuditLog.ENTITY_PROFILE, saved.getId(),
                BusinessAuditEventType.PROFILE_UPDATED, null, null, actor.userId(),
                BusinessAuditLog.json("companyName", saved.getCompanyName()),
                clock.instant()));
        return saved;
    }

    @Override
    public BusinessProfile submitMine(Actor actor) {
        // Thao tác của Business trên chính hồ sơ mình — cùng tenant pattern với updateMine.
        UUID tenantId = actor == null ? null : actor.businessProfileId();
        if (tenantId == null) {
            throw new BusinessProfileNotFoundException(null);
        }
        BusinessProfile profile = load(tenantId);
        String from = profile.getReviewStatus().name();
        profile.submitForReview(clock.instant());
        BusinessProfile saved = repository.save(profile);
        appendReviewAudit(saved, BusinessAuditEventType.PROFILE_SUBMITTED, from,
                saved.getReviewStatus().name(), actor.userId(), null);
        return saved;
    }

    @Override
    public BusinessProfile approve(Actor actor, UUID profileId) {
        assertAdmin(actor);
        BusinessProfile profile = load(profileId);
        // Duyệt gộp (FC5): giấy chứng nhận sản phẩm duyệt TRƯỚC, rồi mới duyệt thông tin công ty.
        // Hồ sơ APPROVED = mở khoá toàn bộ (tạo chiến dịch + mời KOC).
        if (!certificateRepository.existsApprovedByBusinessProfileId(profileId)) {
            throw new DomainRuleViolationException(
                    "Cần duyệt ít nhất một giấy chứng nhận sản phẩm trước khi duyệt hồ sơ công ty");
        }
        String from = profile.getReviewStatus().name();
        profile.approve(actor.userId(), clock.instant());
        BusinessProfile saved = repository.save(profile);
        appendReviewAudit(saved, BusinessAuditEventType.PROFILE_APPROVED, from,
                BusinessReviewStatus.APPROVED.name(), actor.userId(), null);
        // Email duyệt chỉ đi khi DB commit (listener AFTER_COMMIT ở infra).
        eventPublisher.publish(new BusinessProfileApprovedEvent(saved.getId(),
                saved.getCompanyName(), saved.getOwnerUserId(), saved.getOwnerEmail(),
                actor.userId(), saved.getReviewedAt()));
        return saved;
    }

    @Override
    public BusinessProfile reject(Actor actor, UUID profileId, String reason) {
        assertAdmin(actor);
        BusinessProfile profile = load(profileId);
        String from = profile.getReviewStatus().name();
        profile.reject(actor.userId(), reason, clock.instant());
        BusinessProfile saved = repository.save(profile);
        appendReviewAudit(saved, BusinessAuditEventType.PROFILE_REJECTED, from,
                BusinessReviewStatus.REJECTED.name(), actor.userId(),
                BusinessAuditLog.json("reason", saved.getRejectionReason()));
        eventPublisher.publish(new BusinessProfileRejectedEvent(saved.getId(),
                saved.getCompanyName(), saved.getOwnerUserId(), saved.getOwnerEmail(),
                saved.getRejectionReason(), actor.userId(), saved.getReviewedAt()));
        return saved;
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
    private BusinessProfile load(UUID profileId) {
        return repository.findById(profileId)
                .orElseThrow(() -> new BusinessProfileNotFoundException(profileId));
    }

    private void assertAdmin(Actor actor) {
        if (actor == null || actor.role() != UserRole.ADMIN) {
            throw new OperationNotPermittedException("Chỉ Admin được duyệt hồ sơ doanh nghiệp");
        }
    }

    private void appendReviewAudit(BusinessProfile profile, BusinessAuditEventType eventType,
                                   String statusFrom, String statusTo, UUID actorId, String payload) {
        auditLog.append(BusinessAuditLog.append(profile.getId(), BusinessAuditLog.ENTITY_PROFILE,
                profile.getId(), eventType, statusFrom, statusTo, actorId, payload, clock.instant()));
    }
}
