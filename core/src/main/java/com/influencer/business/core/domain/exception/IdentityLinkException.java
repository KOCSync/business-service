package com.influencer.business.core.domain.exception;

/**
 * Gọi identity-service gắn tenant thất bại. Adapter (infra) bắt lỗi HTTP
 * rồi ném exception này; use case rollback bù (compensating delete).
 */
public class IdentityLinkException extends DomainException {

    public IdentityLinkException(String message) {
        super(message);
    }

    public IdentityLinkException(String message, Throwable cause) {
        super(message);
        initCause(cause);
    }
}
