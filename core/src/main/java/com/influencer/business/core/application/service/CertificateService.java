package com.influencer.business.core.application.service;

import com.influencer.business.core.application.port.in.Actor;
import com.influencer.business.core.application.port.in.ManageCertificateUseCase;
import com.influencer.business.core.application.port.out.CertificateRepositoryPort;
import com.influencer.business.core.domain.exception.OperationNotPermittedException;
import com.influencer.business.core.domain.model.BusinessCertificate;

import java.time.Clock;
import java.util.List;
import java.util.Objects;

/**
 * Upload / xem giấy chứng nhận — doanh nghiệp phải có ít nhất 1 giấy
 * APPROVED ("viewable") trước khi được mời KOC quảng bá sản phẩm.
 */
public class CertificateService implements ManageCertificateUseCase {

    /** Giới hạn file — tránh phình DB (byte[] lưu trong bảng). */
    private static final int MAX_FILE_BYTES = 5 * 1024 * 1024;

    private final CertificateRepositoryPort certificateRepository;
    private final Clock clock;

    public CertificateService(CertificateRepositoryPort certificateRepository, Clock clock) {
        this.certificateRepository = Objects.requireNonNull(certificateRepository, "certificateRepository");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public BusinessCertificate upload(Actor actor, UploadCommand command) {
        requireProfile(actor);
        if (command == null || command.name() == null || command.name().isBlank()) {
            throw new IllegalArgumentException("name is required");
        }
        if (command.fileData() == null || command.fileData().length == 0) {
            throw new IllegalArgumentException("file is required");
        }
        if (command.fileData().length > MAX_FILE_BYTES) {
            throw new IllegalArgumentException("File tối đa 5MB");
        }
        if (command.fileType() == null || command.fileType().isBlank()) {
            throw new IllegalArgumentException("fileType is required");
        }
        return certificateRepository.save(BusinessCertificate.create(
                actor.businessProfileId(), command.name().trim(), command.fileType(),
                command.fileData(), clock.instant()));
    }

    @Override
    public List<BusinessCertificate> listMine(Actor actor) {
        requireProfile(actor);
        return certificateRepository.findByBusinessProfileId(actor.businessProfileId());
    }

    @Override
    public boolean hasApprovedCertificate(Actor actor) {
        requireProfile(actor);
        return certificateRepository.existsApprovedByBusinessProfileId(actor.businessProfileId());
    }

    /** Tenant boundary BR-8.3 — chưa link doanh nghiệp thì không thao tác được. */
    private static void requireProfile(Actor actor) {
        if (actor == null || actor.businessProfileId() == null) {
            throw new OperationNotPermittedException(
                    "Tài khoản chưa liên kết doanh nghiệp - tạo hồ sơ trước khi dùng");
        }
    }
}
