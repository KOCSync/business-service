package com.influencer.business.core.domain.model;

import com.influencer.business.core.domain.exception.DomainRuleViolationException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Duyệt giấy: giấy cũ chỉ còn file_path (file trên pod đã bỏ) không được APPROVED. */
class BusinessCertificateReviewTest {

    private static final Instant NOW = Instant.parse("2027-01-01T00:00:00Z");

    private static BusinessCertificate legacy() {
        return BusinessCertificate.restore(UUID.randomUUID(), UUID.randomUUID(), "Giấy cũ", "application/pdf",
                "biz/c/old.pdf", null, 10, BusinessCertificate.STATUS_PENDING, NOW, null, null);
    }

    @Test
    void uploadCert_approve_ok() {
        BusinessCertificate cert = BusinessCertificate.createFromUpload(UUID.randomUUID(), UUID.randomUUID(), "G",
                "application/pdf", UUID.randomUUID(), 10, NOW);
        cert.review(BusinessCertificate.STATUS_APPROVED, "ok", NOW);
        assertThat(cert.isApproved()).isTrue();
    }

    @Test
    void legacyCertWithoutFileId_approve_refused() {
        BusinessCertificate cert = legacy();
        assertThatThrownBy(() -> cert.review(BusinessCertificate.STATUS_APPROVED, null, NOW))
                .isInstanceOf(DomainRuleViolationException.class);
        assertThat(cert.getStatus()).isEqualTo(BusinessCertificate.STATUS_PENDING);
    }

    @Test
    void legacyCertWithoutFileId_reject_ok() {
        BusinessCertificate cert = legacy();
        cert.review(BusinessCertificate.STATUS_REJECTED, "Nộp lại file", NOW);
        assertThat(cert.getStatus()).isEqualTo(BusinessCertificate.STATUS_REJECTED);
    }
}
