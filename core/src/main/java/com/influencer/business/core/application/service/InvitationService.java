package com.influencer.business.core.application.service;

import com.influencer.business.core.application.port.in.Actor;
import com.influencer.business.core.application.port.in.ManageInvitationUseCase;
import com.influencer.business.core.application.port.out.InvitationRepositoryPort;
import com.influencer.business.core.application.port.out.KocEligibilityPort;
import com.influencer.business.core.application.port.out.KocEligibilityPort.KocEligibility;
import com.influencer.business.core.domain.exception.DomainRuleViolationException;
import com.influencer.business.core.domain.exception.OperationNotPermittedException;
import com.influencer.business.core.domain.model.BusinessInvitation;

import java.time.Clock;
import java.util.Objects;
import java.util.UUID;

/**
 * Gate BR-0.1: chỉ invite KOC đạt đủ 4 điều kiện — hồ sơ cá nhân hoàn thiện,
 * liên kết ≥1 tài khoản MXH, kycStatus=APPROVED, CCCD khai báo khớp CCCD đã
 * verify (documentMatched ≠ false). Vi phạm → 403.
 */
public class InvitationService implements ManageInvitationUseCase {

    private static final String KYC_APPROVED = "APPROVED";

    private final InvitationRepositoryPort invitationRepository;
    private final KocEligibilityPort kocEligibilityPort;
    private final Clock clock;

    public InvitationService(InvitationRepositoryPort invitationRepository,
                             KocEligibilityPort kocEligibilityPort,
                             Clock clock) {
        this.invitationRepository = Objects.requireNonNull(invitationRepository, "invitationRepository");
        this.kocEligibilityPort = Objects.requireNonNull(kocEligibilityPort, "kocEligibilityPort");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public BusinessInvitation invite(Actor actor, UUID kocId) {
        if (actor == null || actor.businessProfileId() == null) {
            throw new OperationNotPermittedException(
                    "Tài khoản chưa liên kết doanh nghiệp — tạo hồ sơ trước khi invite KOC");
        }
        KocEligibility eligibility = kocEligibilityPort.getEligibility(kocId)
                .orElseThrow(() -> new OperationNotPermittedException("Không tìm thấy hồ sơ KOC"));
        if (!eligibility.profileCompleted()) {
            throw new OperationNotPermittedException(
                    "BR-0.1: hồ sơ cá nhân chưa hoàn thiện (cần bio, danh mục, khu vực, đơn giá) — không được invite");
        }
        if (eligibility.socialAccountCount() < 1) {
            throw new OperationNotPermittedException(
                    "BR-0.1: chưa liên kết tài khoản mạng xã hội — không được invite");
        }
        if (!KYC_APPROVED.equals(eligibility.kycStatus())) {
            throw new OperationNotPermittedException(
                    "BR-0.1: chỉ KOC đã xác thực danh tính (kycStatus=APPROVED) mới được invite — hiện tại: "
                            + eligibility.kycStatus());
        }
        if (Boolean.FALSE.equals(eligibility.documentMatched())) {
            throw new OperationNotPermittedException(
                    "BR-0.1: số CCCD khai báo không khớp CCCD đã xác thực — không được invite");
        }
        if (invitationRepository.existsByBusinessProfileIdAndKocId(actor.businessProfileId(), kocId)) {
            throw new DomainRuleViolationException("Đã invite KOC này rồi");
        }
        return invitationRepository.save(
                BusinessInvitation.create(actor.businessProfileId(), kocId, clock.instant()));
    }
}
