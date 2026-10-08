package com.influencer.business.core.application.port.in;

import com.influencer.business.core.domain.model.BusinessCertificate;

import java.time.Instant;
import java.util.UUID;

/** ADMIN duyệt giấy chứng nhận — APPROVED / REJECTED (chỉ duyệt 1 lần). */
public interface ReviewCertificateUseCase {

    BusinessCertificate review(Actor actor, UUID certificateId, String status, String notes, Instant now);
}
