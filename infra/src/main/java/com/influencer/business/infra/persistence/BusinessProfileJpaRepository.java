package com.influencer.business.infra.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface BusinessProfileJpaRepository extends JpaRepository<BusinessProfileJpaEntity, UUID> {

    Optional<BusinessProfileJpaEntity> findByTaxCode(String taxCode);

    Optional<BusinessProfileJpaEntity> findByCode(String code);

    boolean existsByCode(String code);
}
