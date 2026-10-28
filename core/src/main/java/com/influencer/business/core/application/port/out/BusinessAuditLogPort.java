package com.influencer.business.core.application.port.out;

import com.influencer.business.core.domain.model.BusinessAuditLog;

public interface BusinessAuditLogPort {
    void append(BusinessAuditLog log);
}