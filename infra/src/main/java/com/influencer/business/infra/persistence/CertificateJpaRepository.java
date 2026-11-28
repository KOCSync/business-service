package com.influencer.business.infra.persistence;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CertificateJpaRepository extends JpaRepository<CertificateJpaEntity, UUID> {

    List<CertificateJpaEntity> findByBusinessProfileIdOrderBySubmittedAtDesc(UUID businessProfileId);

    /** Gate "viewable": ít nhất 1 giấy chứng nhận đã được duyệt. */
    @Query("SELECT COUNT(c) > 0 FROM CertificateJpaEntity c "
            + "WHERE c.businessProfileId = :businessProfileId AND c.status = 'APPROVED'")
    boolean existsApprovedByBusinessProfileId(@Param("businessProfileId") UUID businessProfileId);

    /** SELECT ... FOR UPDATE — thay file chạy song song với thay file / duyệt. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM CertificateJpaEntity c WHERE c.id = :id")
    Optional<CertificateJpaEntity> findByIdForUpdate(@Param("id") UUID id);
}
