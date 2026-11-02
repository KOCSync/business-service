package com.influencer.business.core.domain.exception;

/** Thao tác duyệt không hợp lệ với trạng thái hiện tại của hồ sơ. */
public class ReviewStateConflictException extends DomainException {

    public ReviewStateConflictException(String message) {
        super(message);
    }
}
