package com.influencer.business.core.domain.exception;

/** Thao tác bị từ chối theo quy tắc nghiệp vụ, vd caller chưa có tenant (HTTP 403). */
public class OperationNotPermittedException extends DomainException {

    public OperationNotPermittedException(String message) {
        super(message);
    }
}
