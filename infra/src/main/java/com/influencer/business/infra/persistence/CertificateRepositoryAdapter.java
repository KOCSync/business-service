package com.influencer.business.infra.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.influencer.business.core.application.port.out.CertificateRepositoryPort;
import com.influencer.business.core.domain.event.FileReplacedEvent;
import com.influencer.business.core.domain.exception.CertificateNotFoundException;
import com.influencer.business.core.domain.exception.ReviewStateConflictException;
import com.influencer.business.core.domain.model.BusinessCertificate;
import com.influencer.business.infra.persistence.entity.FileReplacedOutboxJpaEntity;
import com.influencer.business.infra.persistence.repository.FileReplacedOutboxJpaRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Outbound adapter: map domain ↔ JPA entity. Core không biết JPA.
 * Giống cấu trúc BusinessProfilePersistenceAdapter (@Transactional(readOnly = true) ở class).
 */
@Component
@Transactional(readOnly = true)
public class CertificateRepositoryAdapter implements CertificateRepositoryPort {

    /** Producer ghi vào event; upload-service dùng làm tên người thao tác. */
    static final String PRODUCER = "business-service";

    private final CertificateJpaRepository repository;
    private final FileReplacedOutboxJpaRepository outbox;
    private final ObjectMapper mapper;

    public CertificateRepositoryAdapter(CertificateJpaRepository repository,
                                        FileReplacedOutboxJpaRepository outbox,
                                        ObjectMapper mapper) {
        this.repository = repository;
        this.outbox = outbox;
        this.mapper = mapper;
    }

    @Override
    @Transactional
    public BusinessCertificate save(BusinessCertificate certificate) {
        return repository.save(CertificateJpaEntity.from(certificate)).toDomain();
    }

    @Override
    public Optional<BusinessCertificate> findById(UUID id) {
        return repository.findById(id).map(CertificateJpaEntity::toDomain);
    }

    @Override
    public List<BusinessCertificate> findByBusinessProfileId(UUID businessProfileId) {
        return repository.findByBusinessProfileIdOrderBySubmittedAtDesc(businessProfileId).stream()
                .map(CertificateJpaEntity::toDomain)
                .toList();
    }

    @Override
    public boolean existsApprovedByBusinessProfileId(UUID businessProfileId) {
        return repository.existsApprovedByBusinessProfileId(businessProfileId);
    }

    @Override
    @Transactional
    public BusinessCertificate saveFileReplacement(BusinessCertificate updated, UUID previousFileId,
                                                   String previousFilePath, FileReplacedEvent event) {
        CertificateJpaEntity current = repository.findByIdForUpdate(updated.getId())
                .orElseThrow(() -> new CertificateNotFoundException("Không tìm thấy giấy chứng nhận"));
        if (!Objects.equals(current.getFileId(), previousFileId)
                || !Objects.equals(current.getFilePath(), previousFilePath)
                || BusinessCertificate.STATUS_APPROVED.equals(current.getStatus())) {
            throw new ReviewStateConflictException(
                    "Giấy chứng nhận vừa thay đổi (thay file hoặc được duyệt) — tải lại rồi thử lại");
        }
        BusinessCertificate saved = repository.save(CertificateJpaEntity.from(updated)).toDomain();
        if (event != null) {
            outbox.save(FileReplacedOutboxJpaEntity.of(event.eventId(), event.entityId(), payload(event),
                    event.occurredAt()));
        }
        return saved;
    }

    private String payload(FileReplacedEvent e) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("eventId", e.eventId().toString());
        p.put("eventType", FileReplacedEvent.TYPE);
        p.put("producer", PRODUCER);
        p.put("oldFileId", e.oldFileId().toString());
        p.put("newFileId", e.newFileId().toString());
        p.put("entityType", e.entityType());
        p.put("entityId", e.entityId().toString());
        p.put("ownerUserId", e.ownerUserId().toString());
        p.put("occurredAt", e.occurredAt().toString());
        try {
            return mapper.writeValueAsString(p);
        } catch (JsonProcessingException ex) {
            // fail-closed: không ghi được outbox thì không ghi đè file (rollback cả transaction)
            throw new IllegalStateException("Không ghi được outbox file-replaced " + e.eventId(), ex);
        }
    }
}
