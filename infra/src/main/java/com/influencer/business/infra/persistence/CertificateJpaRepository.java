package com.influencer.business.infra.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface CertificateJpaRepository extends JpaRepository<CertificateJpaEntity, UUID> {

    List<CertificateJpaEntity> findByBusinessProfileIdOrderBySubmittedAtDesc(UUID businessProfileId);

    /** Gate "viewable": ít nhất 1 giấy chứng nhận đã được duyệt. */
    @Query("SELECT COUNT(c) > 0 FROM CertificateJpaEntity c "
            + "WHERE c.businessProfileId = :businessProfileId AND c.status = 'APPROVED'")
    boolean existsApprovedByBusinessProfileId(@Param("businessProfileId") UUID businessProfileId);
}
