package com.influencer.business.core.domain.model;

public enum BusinessAuditEventType {

    PROFILE_CREATED,
    PROFILE_UPDATED,
    PROFILE_DELETED,
    PROFILE_SUBMITTED,
    PROFILE_APPROVED,
    PROFILE_REJECTED,

    CERTIFICATE_UPLOADED,
    CERTIFICATE_REVIEWED,
    CERTIFICATE_FILE_REPLACED,

    ERROR
}
