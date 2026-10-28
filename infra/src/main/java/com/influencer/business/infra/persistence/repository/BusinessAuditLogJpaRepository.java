package com.influencer.business.infra.persistence.repository;

import com.influencer.business.infra.persistence.entity.BusinessAuditLogJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface BusinessAuditLogJpaRepository extends JpaRepository<BusinessAuditLogJpaEntity, UUID> {
}