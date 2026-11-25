package com.influencer.business.infra.persistence;

import com.influencer.business.core.application.port.out.BusinessProfileRepositoryPort;
import com.influencer.business.core.domain.exception.TaxCodeAlreadyUsedException;
import com.influencer.business.core.domain.model.BusinessProfile;
import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PersistenceContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Outbound adapter: map domain ↔ JPA entity. Core không biết JPA.
 *
 * <p>Cấu trúc transaction giống bản tham chiếu: {@code @Transactional(readOnly = true)}
 * ở cấp class cho các lệnh đọc, {@code @Transactional} riêng cho lệnh ghi —
 * core giữ thuần Java, không gắn annotation Spring.</p>
 */
@Component
@Transactional(readOnly = true)
public class BusinessProfilePersistenceAdapter implements BusinessProfileRepositoryPort {

    private final BusinessProfileJpaRepository repository;

    @PersistenceContext
    private EntityManager entityManager;

    public BusinessProfilePersistenceAdapter(BusinessProfileJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public BusinessProfile save(BusinessProfile profile) {
        BusinessProfileJpaEntity entity = toEntity(profile);
        try {
            if (repository.existsById(entity.getId())) {
                // Row đã có → merge: UPDATE ... WHERE version = <version đã đọc> (CAS, F1).
                // saveAndFlush ném lỗi ngay trong method → dịch tại proxy → 409.
                return toDomain(repository.saveAndFlush(entity));
            }
            // Row mới → persist: version phải null để Hibernate coi là transient
            // (id assigned + version!=null bị coi là detached → "detached passed to persist").
            // Hibernate tự gán 0 khi INSERT.
            entity.setVersion(null);
            entityManager.persist(entity);
            entityManager.flush();
            return toDomain(entity);
        } catch (OptimisticLockException e) {
            throw new OptimisticLockingFailureException("Version conflict on business_profiles", e);
        } catch (DataIntegrityViolationException e) {
            // F4 — chống race: pre-check core vừa lọt nhưng insert song song đã chiếm mã trước.
            // Chỉ lỗi TRÙNG (23505) mới là "mã số thuế đã dùng". Lỗi dữ liệu khác khi Business sửa
            // hồ sơ của chính mình (quá dài, NOT NULL, ...) ném tiếp → 422, không báo nhầm 409.
            if (profile.getTaxCode() != null && isUniqueViolation(e)) {
                throw new TaxCodeAlreadyUsedException(profile.getTaxCode());
            }
            throw e;
        }
    }

    private static boolean isUniqueViolation(DataIntegrityViolationException e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof java.sql.SQLException sql && "23505".equals(sql.getSQLState())) {
                return true;
            }
        }
        return false;
    }

    @Override
    public Optional<BusinessProfile> findById(UUID id) {
        return repository.findById(id).map(BusinessProfilePersistenceAdapter::toDomain);
    }

    @Override
    public Optional<BusinessProfile> findByTaxCode(String taxCode) {
        if (taxCode == null) {
            return Optional.empty();
        }
        return repository.findByTaxCode(taxCode).map(BusinessProfilePersistenceAdapter::toDomain);
    }

    @Override
    public Optional<BusinessProfile> findByCode(String code) {
        return repository.findByCode(code).map(BusinessProfilePersistenceAdapter::toDomain);
    }

    @Override
    public List<BusinessProfile> findAll() {
        return repository.findAll().stream()
                .map(BusinessProfilePersistenceAdapter::toDomain)
                .toList();
    }

    @Override
    public boolean existsById(UUID id) {
        return repository.existsById(id);
    }

    @Override
    public boolean existsByCode(String code) {
        return repository.existsByCode(code);
    }

    @Override
    @Transactional
    public void deleteById(UUID id) {
        repository.deleteById(id);
    }

    private static BusinessProfileJpaEntity toEntity(BusinessProfile domain) {
        BusinessProfileJpaEntity entity = new BusinessProfileJpaEntity();
        entity.setId(domain.getId());
        entity.setCode(domain.getCode());
        entity.setCompanyName(domain.getCompanyName());
        entity.setTaxCode(domain.getTaxCode());
        entity.setIndustry(domain.getIndustry());
        entity.setAddress(domain.getAddress());
        entity.setOwnerUserId(domain.getOwnerUserId());
        entity.setOwnerEmail(domain.getOwnerEmail());
        entity.setReviewStatus(domain.getReviewStatus());
        entity.setRejectionReason(domain.getRejectionReason());
        entity.setReviewedBy(domain.getReviewedBy());
        entity.setReviewedAt(toLocalDateTime(domain.getReviewedAt()));
        entity.setCreatedAt(toLocalDateTime(domain.getCreatedAt()));
        entity.setUpdatedAt(toLocalDateTime(domain.getUpdatedAt()));
        entity.setVersion(domain.getVersion());
        return entity;
    }

    private static BusinessProfile toDomain(BusinessProfileJpaEntity entity) {
        return BusinessProfile.restore(
                entity.getId(),
                entity.getCode(),
                entity.getCompanyName(),
                entity.getTaxCode(),
                entity.getIndustry(),
                entity.getAddress(),
                entity.getOwnerUserId(),
                entity.getOwnerEmail(),
                entity.getReviewStatus(),
                entity.getRejectionReason(),
                entity.getReviewedBy(),
                toInstant(entity.getReviewedAt()),
                toInstant(entity.getCreatedAt()),
                toInstant(entity.getUpdatedAt()),
                entity.getVersion());
    }

    private static LocalDateTime toLocalDateTime(Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static Instant toInstant(LocalDateTime localDateTime) {
        return localDateTime == null ? null : localDateTime.toInstant(ZoneOffset.UTC);
    }
}
