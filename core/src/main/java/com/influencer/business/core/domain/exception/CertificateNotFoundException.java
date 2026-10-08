package com.influencer.business.core.domain.exception;

/** Không tìm thấy giấy chứng nhận theo id (HTTP 404). */
public class CertificateNotFoundException extends DomainException {

    public CertificateNotFoundException(String message) {
        super(message);
    }
}
