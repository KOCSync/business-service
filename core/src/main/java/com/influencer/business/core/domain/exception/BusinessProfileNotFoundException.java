package com.influencer.business.core.domain.exception;

import java.util.UUID;

/** Không tìm thấy hồ sơ doanh nghiệp (HTTP 404). */
public class BusinessProfileNotFoundException extends DomainException {

    public BusinessProfileNotFoundException(UUID id) {
        super("BusinessProfile not found with id: '" + id + "'");
    }

    public static BusinessProfileNotFoundException forCode(String code) {
        return new BusinessProfileNotFoundException("BusinessProfile not found with code: '" + code + "'");
    }

    private BusinessProfileNotFoundException(String message) {
        super(message);
    }
}
