package com.influencer.business.core.application.service;

import com.influencer.business.core.application.port.in.Actor;
import com.influencer.business.core.application.port.in.ManageCertificateUseCase.FromUploadCommand;
import com.influencer.business.core.application.port.out.BusinessAuditLogPort;
import com.influencer.business.core.application.port.out.CertificateRepositoryPort;
import com.influencer.business.core.application.port.out.FileStoragePort;
import com.influencer.business.core.application.port.out.UploadFilePort;
import com.influencer.business.core.domain.event.FileReplacedEvent;
import com.influencer.business.core.domain.exception.CertificateNotFoundException;
import com.influencer.business.core.domain.exception.DomainRuleViolationException;
import com.influencer.business.core.domain.model.BusinessAuditEventType;
import com.influencer.business.core.domain.model.BusinessAuditLog;
import com.influencer.business.core.domain.model.BusinessCertificate;
import com.influencer.business.core.domain.model.UserRole;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Nộp giấy qua upload-service + thay file (event upload.file-replaced). */
class CertificateServiceFileTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-29T03:00:00Z"), ZoneOffset.UTC);
    private static final UUID BIZ = UUID.randomUUID();
    private static final UUID USER = UUID.randomUUID();
    private final Actor actor = new Actor(USER, UserRole.BUSINESS, BIZ);

    private final Repo repo = new Repo();
    private final Uploads uploads = new Uploads();
    private final Storage storage = new Storage();
    private final List<BusinessAuditLog> audit = new ArrayList<>();
    private final BusinessAuditLogPort auditPort = audit::add;
    private final CertificateService service = new CertificateService(repo, storage, auditPort, CLOCK, uploads);

    @Test
    void submitFromUpload_attachesThenSavesWithVerifiedType() {
        UUID fileId = UUID.randomUUID();
        BusinessCertificate cert = service.submitFromUpload(actor, new FromUploadCommand("  Giấy ATTP ", fileId));

        assertThat(uploads.attached).containsExactly(fileId + "->" + cert.getId());
        assertThat(cert.getFileId()).isEqualTo(fileId);
        assertThat(cert.getFilePath()).isNull();
        assertThat(cert.getName()).isEqualTo("Giấy ATTP");
        assertThat(cert.getFileType()).isEqualTo("application/pdf");
        assertThat(cert.getStatus()).isEqualTo(BusinessCertificate.STATUS_PENDING);
        assertThat(audit).extracting(BusinessAuditLog::getEventType)
                .containsExactly(BusinessAuditEventType.CERTIFICATE_UPLOADED);
    }

    @Test
    void submitFromUpload_saveFails_deletesAttachedFile() {
        repo.failSave = true;
        UUID fileId = UUID.randomUUID();

        assertThatThrownBy(() -> service.submitFromUpload(actor, new FromUploadCommand("G", fileId)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(uploads.deleted).containsExactly(fileId);
    }

    @Test
    void replaceFile_uploadCert_writesEventAndResetsToPending() {
        UUID oldFile = UUID.randomUUID();
        BusinessCertificate cert = repo.put(BusinessCertificate.restore(UUID.randomUUID(), BIZ, "G", "image/png",
                null, oldFile, 10, BusinessCertificate.STATUS_REJECTED, CLOCK.instant(), CLOCK.instant(), "mờ"));
        UUID newFile = UUID.randomUUID();

        BusinessCertificate saved = service.replaceFile(actor, cert.getId(), newFile);

        assertThat(saved.getFileId()).isEqualTo(newFile);
        assertThat(saved.getStatus()).isEqualTo(BusinessCertificate.STATUS_PENDING);
        assertThat(saved.getReviewNotes()).isNull();
        assertThat(repo.events).hasSize(1);
        FileReplacedEvent e = repo.events.get(0);
        assertThat(e.oldFileId()).isEqualTo(oldFile);
        assertThat(e.newFileId()).isEqualTo(newFile);
        assertThat(e.entityType()).isEqualTo("certificate");
        assertThat(e.entityId()).isEqualTo(cert.getId());
        assertThat(e.ownerUserId()).isEqualTo(USER);
        assertThat(repo.previous).containsExactly(oldFile + "|null");
        assertThat(storage.deleted).isEmpty();
        assertThat(audit).extracting(BusinessAuditLog::getEventType)
                .containsExactly(BusinessAuditEventType.CERTIFICATE_FILE_REPLACED);
    }

    @Test
    void replaceFile_legacyCert_deletesStorageObjectNoEvent() {
        BusinessCertificate cert = repo.put(BusinessCertificate.restore(UUID.randomUUID(), BIZ, "G", "image/png",
                "biz/c/old.png", null, 10, BusinessCertificate.STATUS_PENDING, CLOCK.instant(), null, null));

        BusinessCertificate saved = service.replaceFile(actor, cert.getId(), UUID.randomUUID());

        assertThat(saved.getFilePath()).isNull();
        assertThat(repo.events).containsExactly((FileReplacedEvent) null);
        assertThat(storage.deleted).containsExactly("biz/c/old.png");
    }

    @Test
    void replaceFile_approved_refusedBeforeAttach() {
        BusinessCertificate cert = repo.put(BusinessCertificate.restore(UUID.randomUUID(), BIZ, "G", "image/png",
                null, UUID.randomUUID(), 10, BusinessCertificate.STATUS_APPROVED, CLOCK.instant(), CLOCK.instant(), null));

        assertThatThrownBy(() -> service.replaceFile(actor, cert.getId(), UUID.randomUUID()))
                .isInstanceOf(DomainRuleViolationException.class);
        assertThat(uploads.attached).isEmpty();
    }

    @Test
    void replaceFile_otherBusiness_notFound() {
        BusinessCertificate cert = repo.put(BusinessCertificate.restore(UUID.randomUUID(), UUID.randomUUID(), "G",
                "image/png", null, UUID.randomUUID(), 10, BusinessCertificate.STATUS_PENDING, CLOCK.instant(), null, null));

        assertThatThrownBy(() -> service.replaceFile(actor, cert.getId(), UUID.randomUUID()))
                .isInstanceOf(CertificateNotFoundException.class);
        assertThat(uploads.attached).isEmpty();
    }

    @Test
    void replaceFile_sameFile_noop_andSaveConflict_deletesNewFile() {
        UUID oldFile = UUID.randomUUID();
        BusinessCertificate cert = repo.put(BusinessCertificate.restore(UUID.randomUUID(), BIZ, "G", "image/png",
                null, oldFile, 10, BusinessCertificate.STATUS_PENDING, CLOCK.instant(), null, null));

        assertThat(service.replaceFile(actor, cert.getId(), oldFile).getFileId()).isEqualTo(oldFile);
        assertThat(uploads.attached).isEmpty();

        repo.failReplace = true;
        UUID newFile = UUID.randomUUID();
        assertThatThrownBy(() -> service.replaceFile(actor, cert.getId(), newFile))
                .isInstanceOf(IllegalStateException.class);
        assertThat(uploads.deleted).containsExactly(newFile);
    }

    // ------------------------------------------------------------------ fakes

    private static final class Repo implements CertificateRepositoryPort {
        final Map<UUID, BusinessCertificate> rows = new HashMap<>();
        final List<FileReplacedEvent> events = new ArrayList<>();
        final List<String> previous = new ArrayList<>();
        boolean failSave;
        boolean failReplace;

        BusinessCertificate put(BusinessCertificate c) {
            rows.put(c.getId(), c);
            return c;
        }

        @Override public BusinessCertificate save(BusinessCertificate c) {
            if (failSave) throw new IllegalStateException("db down");
            return put(c);
        }
        @Override public Optional<BusinessCertificate> findById(UUID id) { return Optional.ofNullable(rows.get(id)); }
        @Override public List<BusinessCertificate> findByBusinessProfileId(UUID id) { return List.of(); }
        @Override public boolean existsApprovedByBusinessProfileId(UUID id) { return false; }

        @Override
        public BusinessCertificate saveFileReplacement(BusinessCertificate updated, UUID previousFileId,
                                                       String previousFilePath, FileReplacedEvent event) {
            if (failReplace) throw new IllegalStateException("conflict");
            previous.add(previousFileId + "|" + previousFilePath);
            events.add(event);
            return put(updated);
        }
    }

    private static final class Uploads implements UploadFilePort {
        final List<String> attached = new ArrayList<>();
        final List<UUID> deleted = new ArrayList<>();

        @Override
        public AttachedFile attachCertificate(UUID fileId, UUID ownerUserId, UUID certificateId) {
            attached.add(fileId + "->" + certificateId);
            return new AttachedFile(fileId, "application/pdf", 2048);
        }

        @Override public String signedUrl(UUID fileId, Duration ttl) { return "https://x/" + fileId; }
        @Override public void delete(UUID fileId) { deleted.add(fileId); }
    }

    private static final class Storage implements FileStoragePort {
        final List<String> deleted = new ArrayList<>();

        @Override public String save(String relativePath, InputStream data, long contentLength) { return relativePath; }
        @Override public String getSignedUrl(String relativePath, Duration ttl) { return null; }
        @Override public void delete(String relativePath) { deleted.add(relativePath); }
        @Override public InputStream open(String relativePath) { return null; }
        @Override public boolean verifySignedUrl(String relativePath, Instant expiresAt, String signature) { return false; }
    }
}
