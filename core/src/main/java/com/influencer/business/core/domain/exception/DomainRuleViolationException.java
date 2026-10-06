package com.influencer.business.core.domain.exception;

/** Vi phạm quy tắc nghiệp vụ trong domain (HTTP 422). */
public class DomainRuleViolationException extends DomainException {

    public DomainRuleViolationException(String message) {
        super(message);
    }
}
