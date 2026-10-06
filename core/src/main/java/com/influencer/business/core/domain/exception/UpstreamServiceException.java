package com.influencer.business.core.domain.exception;

/**
 * Gọi service nội bộ khác (koc-service...) thất bại/không khả dụng.
 * Adapter (infra) bắt RestClientException rồi ném exception này;
 * api layer map sang 502 ProblemDetail (khác bug nội bộ = 500).
 */
public class UpstreamServiceException extends DomainException {

    public UpstreamServiceException(String message) {
        super(message);
    }

    public UpstreamServiceException(String message, Throwable cause) {
        super(message);
        initCause(cause);
    }
}