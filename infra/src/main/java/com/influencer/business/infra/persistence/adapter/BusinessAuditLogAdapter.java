package com.influencer.business.infra.persistence.adapter;

import com.influencer.business.core.application.port.out.BusinessAuditLogPort;
import com.influencer.business.core.domain.model.BusinessAuditLog;
import com.influencer.business.infra.persistence.entity.BusinessAuditLogJpaEntity;
import com.influencer.business.infra.persistence.repository.BusinessAuditLogJpaRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class BusinessAuditLogAdapter implements BusinessAuditLogPort {

    private final BusinessAuditLogJpaRepository jpaRepository;

    public BusinessAuditLogAdapter(BusinessAuditLogJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    @Transactional
    public void append(BusinessAuditLog log) {
        jpaRepository.save(BusinessAuditLogJpaEntity.from(log));
    }
}