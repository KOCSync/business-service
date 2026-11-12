package com.influencer.business.infra.persistence.repository;

import com.influencer.business.infra.persistence.entity.BusinessProfileReviewOutboxJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface BusinessProfileReviewOutboxJpaRepository
        extends JpaRepository<BusinessProfileReviewOutboxJpaEntity, UUID> {

    @Query(value = "SELECT * FROM business_profile_review_outbox WHERE published_at IS NULL " +
            "ORDER BY occurred_at ASC LIMIT 100 FOR UPDATE SKIP LOCKED", nativeQuery = true)
    List<BusinessProfileReviewOutboxJpaEntity> claimPendingBatch();
}
