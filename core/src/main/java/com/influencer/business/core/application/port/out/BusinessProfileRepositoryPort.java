package com.influencer.business.core.application.port.out;

import com.influencer.business.core.domain.model.BusinessProfile;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Outbound port: lưu trữ hồ sơ. Adapter JPA (infra) triển khai. */
public interface BusinessProfileRepositoryPort {

    BusinessProfile save(BusinessProfile profile);

    Optional<BusinessProfile> findById(UUID id);

    /** F4: tra theo mã số thuế (null = không tra — DB cho phép nhiều NULL). */
    Optional<BusinessProfile> findByTaxCode(String taxCode);

    Optional<BusinessProfile> findByCode(String code);

    List<BusinessProfile> findAll();

    boolean existsById(UUID id);

    boolean existsByCode(String code);

    void deleteById(UUID id);
}
