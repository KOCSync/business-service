package com.influencer.business.core.domain.exception;

/**
 * Base exception của domain — core không phụ thuộc Spring,
 * api layer tự map sang ProblemDetail/HTTP status.
 */
public class DomainException extends RuntimeException {

    public DomainException(String message) {
        super(message);
    }
}
