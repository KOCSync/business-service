package com.influencer.business.core.application.service;

import com.influencer.business.core.application.port.in.Actor;
import com.influencer.business.core.application.port.in.ManageBusinessProfileUseCase.CreateCommand;
import com.influencer.business.core.application.port.in.ManageBusinessProfileUseCase.UpdateCommand;
import com.influencer.business.core.application.port.out.BusinessAuditLogPort;
import com.influencer.business.core.application.port.out.BusinessProfileRepositoryPort;
import com.influencer.business.core.application.port.out.CertificateRepositoryPort;
import com.influencer.business.core.domain.model.BusinessCertificate;
import com.influencer.business.core.domain.exception.DomainRuleViolationException;
import com.influencer.business.core.application.port.out.DomainEventPublisher;
import com.influencer.business.core.application.port.out.IdentityLinkPort;
import com.influencer.business.core.domain.exception.BusinessProfileNotFoundException;
import com.influencer.business.core.domain.exception.IdentityLinkException;
import com.influencer.business.core.domain.exception.OperationNotPermittedException;
import com.influencer.business.core.domain.exception.ReviewStateConflictException;
import com.influencer.business.core.domain.exception.TaxCodeAlreadyUsedException;
import com.influencer.business.core.domain.event.BusinessProfileApprovedEvent;
import com.influencer.business.core.domain.event.BusinessProfileRejectedEvent;
import com.influencer.business.core.domain.model.BusinessAuditEventType;
import com.influencer.business.core.domain.model.BusinessAuditLog;
import com.influencer.business.core.domain.model.BusinessProfile;
import com.influencer.business.core.domain.model.BusinessReviewStatus;
import com.influencer.business.core.domain.model.UserRole;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BusinessProfileManagementServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final CreateCommand COMMAND = new CreateCommand("Biz Co", "0123", "retail", "HN");

    private final InMemoryRepository repository = new InMemoryRepository();
    private final RecordingIdentityLink identityLink = new RecordingIdentityLink();
    private final FakeAuditLog auditLog = new FakeAuditLog();
    private final RecordingEventPublisher eventPublisher = new RecordingEventPublisher();
    /** Hồ sơ nào đã có giấy chứng nhận được duyệt (điều kiện duyệt hồ sơ) */
    private final java.util.Set<UUID> approvedCertificateOf = new java.util.HashSet<>();
    private boolean allCertificatesApproved = true;

    private BusinessProfileManagementService service() {
        return new BusinessProfileManagementService(repository, identityLink, auditLog,
                eventPublisher, CLOCK, new CertificateRepositoryPort() {
                    @Override public BusinessCertificate save(BusinessCertificate c) { return c; }
                    @Override public Optional<BusinessCertificate> findById(UUID id) { return Optional.empty(); }
                    @Override public List<BusinessCertificate> findByBusinessProfileId(UUID id) { return List.of(); }
                    @Override public boolean existsApprovedByBusinessProfileId(UUID id) {
                        return allCertificatesApproved || approvedCertificateOf.contains(id);
                    }
                    @Override public BusinessCertificate saveFileReplacement(BusinessCertificate c, UUID f,
                            String p, com.influencer.business.core.domain.event.FileReplacedEvent e) { return c; }
                });
    }

    @Test
    void approve_phatSuKienApprovedCoOwnerEmail() {
        Actor business = new Actor(UUID.randomUUID(), UserRole.BUSINESS, null);
        UUID ownerUserId = business.userId();
        BusinessProfile profile = service().create(business,
                new CreateCommand("Biz Co", "0123", null, null, ownerUserId, "owner@mocskin.vn"));
        Actor admin = new Actor(UUID.randomUUID(), UserRole.ADMIN, null);

        service().approve(admin, profile.getId());

        assertThat(eventPublisher.events).hasSize(1);
        assertThat(eventPublisher.events.get(0)).isInstanceOf(BusinessProfileApprovedEvent.class);
        BusinessProfileApprovedEvent event =
                (BusinessProfileApprovedEvent) eventPublisher.events.get(0);
        assertThat(event.businessId()).isEqualTo(profile.getId());
        assertThat(event.ownerUserId()).isEqualTo(ownerUserId);
        assertThat(event.ownerEmail()).isEqualTo("owner@mocskin.vn");
        assertThat(event.adminId()).isEqualTo(admin.userId());
        assertThat(event.reviewedAt()).isEqualTo(NOW);
    }

    @Test
    void reject_phatSuKienRejectedDuLyDo() {
        BusinessProfile profile = repository.save(BusinessProfile.create("BSN000001", "Biz", null, null, null,
                UUID.randomUUID(), "owner@mocskin.vn", NOW));
        Actor admin = new Actor(UUID.randomUUID(), UserRole.ADMIN, null);

        service().reject(admin, profile.getId(), "Thieu dia chi");

        assertThat(eventPublisher.events).hasSize(1);
        assertThat(eventPublisher.events.get(0)).isInstanceOf(BusinessProfileRejectedEvent.class);
        BusinessProfileRejectedEvent event =
                (BusinessProfileRejectedEvent) eventPublisher.events.get(0);
        assertThat(event.reason()).isEqualTo("Thieu dia chi");
        assertThat(event.ownerUserId()).isEqualTo(profile.getOwnerUserId());
        assertThat(event.ownerEmail()).isEqualTo("owner@mocskin.vn");
    }

    @Test
    void create_quaAdmin_kenOwnerNullVanLuu() {
        Actor admin = new Actor(UUID.randomUUID(), UserRole.ADMIN, null);

        service().create(admin, COMMAND);

        BusinessProfile saved = repository.findAll().get(0);
        assertThat(saved.getOwnerUserId()).isNull();
        assertThat(saved.getOwnerEmail()).isNull();
    }

    @Test
    void nonAdminCannotReview_khongPhatSuKien() {
        BusinessProfile profile = repository.save(BusinessProfile.create("Biz", null, null, null, NOW));
        Actor business = new Actor(UUID.randomUUID(), UserRole.BUSINESS, profile.getId());

        assertThatThrownBy(() -> service().approve(business, profile.getId()))
                .isInstanceOf(OperationNotPermittedException.class);

        assertThat(eventPublisher.events).isEmpty();
    }

    @Test
    void create_ghiAudit() {
        Actor business = new Actor(UUID.randomUUID(), UserRole.BUSINESS, null);

        BusinessProfile created = service().create(business, COMMAND);

        assertThat(auditLog.logs).hasSize(1);
        BusinessAuditLog log = auditLog.logs.get(0);
        assertThat(log.getEventType()).isEqualTo(BusinessAuditEventType.PROFILE_CREATED);
        assertThat(log.getEntityType()).isEqualTo(BusinessAuditLog.ENTITY_PROFILE);
        assertThat(log.getBusinessId()).isEqualTo(created.getId());
    }

    @Test
    void create_businessWithoutTenant_linksCaller() {
        Actor business = new Actor(UUID.randomUUID(), UserRole.BUSINESS, null);

        BusinessProfile created = service().create(business, COMMAND);

        assertThat(identityLink.linkedUserId).isEqualTo(business.userId());
        assertThat(identityLink.linkedProfileId).isEqualTo(created.getId());
        assertThat(repository.findById(created.getId())).isPresent();
    }

    @Test
    void create_businessWithTenant_doesNotLink() {
        BusinessProfile existing = repository.save(BusinessProfile.create("Biz", null, null, null, NOW));
        Actor business = new Actor(UUID.randomUUID(), UserRole.BUSINESS, existing.getId());

        service().create(business, COMMAND);

        assertThat(identityLink.linkedProfileId).isNull();
    }

    @Test
    void create_businessWithStaleTenant_relinksCaller() {
        // Tài khoản cũ: token trỏ tới hồ sơ không còn trong DB business → tự link lại
        Actor business = new Actor(UUID.randomUUID(), UserRole.BUSINESS, UUID.randomUUID());

        BusinessProfile created = service().create(business, COMMAND);

        assertThat(identityLink.linkedUserId).isEqualTo(business.userId());
        assertThat(identityLink.linkedProfileId).isEqualTo(created.getId());
    }

    @Test
    void create_linkFails_deletesProfileAndRethrows() {
        Actor business = new Actor(UUID.randomUUID(), UserRole.BUSINESS, null);
        identityLink.fail = true;

        assertThatThrownBy(() -> service().create(business, COMMAND))
                .isInstanceOf(IdentityLinkException.class);

        assertThat(repository.findAll()).isEmpty();
    }

    @Test
    void update_businessIsRejectedEvenForOwnProfile() {
        Actor business = new Actor(UUID.randomUUID(), UserRole.BUSINESS, UUID.randomUUID());
        BusinessProfile profile = repository.save(BusinessProfile.create("Biz", null, null, null, NOW));

        assertThatThrownBy(() -> service().update(business, profile.getId(),
                new UpdateCommand("New Name", null, null, null)))
                .isInstanceOf(OperationNotPermittedException.class);

        Actor moderator = new Actor(UUID.randomUUID(), UserRole.MODERATOR, null);
        assertThatThrownBy(() -> service().update(moderator, profile.getId(),
                new UpdateCommand("New Name", null, null, null)))
                .isInstanceOf(OperationNotPermittedException.class);
    }

    @Test
    void update_adminCanUpdateAnyProfile() {
        BusinessProfile profile = repository.save(
                BusinessProfile.create("Old Name", null, null, null, NOW));
        Actor admin = new Actor(UUID.randomUUID(), UserRole.ADMIN, null);

        BusinessProfile updated = service().update(admin, profile.getId(),
                new UpdateCommand("New Name", null, null, null));

        assertThat(updated.getCompanyName()).isEqualTo("New Name");
        assertThat(updated.getUpdatedAt()).isEqualTo(NOW);
    }

    @Test
    void updateMine_businessPending_updatesOwnProfile() {
        BusinessProfile profile = repository.save(BusinessProfile.create("Biz", null, null, null, NOW));
        Actor business = new Actor(UUID.randomUUID(), UserRole.BUSINESS, profile.getId());

        BusinessProfile updated = service().updateMine(business,
                new UpdateCommand("Mine Fixed", null, null, "HN"));

        assertThat(updated.getCompanyName()).isEqualTo("Mine Fixed");
        assertThat(updated.getReviewStatus()).isEqualTo(BusinessReviewStatus.PENDING);
    }

    @Test
    void updateMine_businessApproved_isBlocked() {
        BusinessProfile profile = repository.save(BusinessProfile.create("Biz", null, null, null, NOW));
        Actor admin = new Actor(UUID.randomUUID(), UserRole.ADMIN, null);
        service().approve(admin, profile.getId());
        Actor business = new Actor(UUID.randomUUID(), UserRole.BUSINESS, profile.getId());

        assertThatThrownBy(() -> service().updateMine(business,
                new UpdateCommand("Try Again", null, null, null)))
                .isInstanceOf(OperationNotPermittedException.class)
                .hasMessageContaining("đã được duyệt");
    }

    @Test
    void updateMine_businessRejected_reSubmitFlowAllowedEdit() {
        BusinessProfile profile = repository.save(BusinessProfile.create("Biz", null, null, null, NOW));
        Actor admin = new Actor(UUID.randomUUID(), UserRole.ADMIN, null);
        service().reject(admin, profile.getId(), "Fix address");
        Actor business = new Actor(UUID.randomUUID(), UserRole.BUSINESS, profile.getId());

        BusinessProfile updated = service().updateMine(business,
                new UpdateCommand("Biz Fixed", null, null, null));

        assertThat(updated.getCompanyName()).isEqualTo("Biz Fixed");
        assertThat(updated.getReviewStatus()).isEqualTo(BusinessReviewStatus.REJECTED);
    }

    @Test
    void updateMine_adminTenantAllowed() {
        BusinessProfile profile = repository.save(BusinessProfile.create("Biz", null, null, null, NOW));
        service().approve(new Actor(UUID.randomUUID(), UserRole.ADMIN, null), profile.getId());
        Actor adminTenant = new Actor(UUID.randomUUID(), UserRole.ADMIN, profile.getId());

        BusinessProfile updated = service().updateMine(adminTenant,
                new UpdateCommand("Admin Edit", null, null, null));

        assertThat(updated.getCompanyName()).isEqualTo("Admin Edit");
        assertThat(updated.getReviewStatus()).isEqualTo(BusinessReviewStatus.APPROVED);
    }

    @Test
    void updateMine_noTenant_notFound() {
        Actor business = new Actor(UUID.randomUUID(), UserRole.BUSINESS, null);

        assertThatThrownBy(() -> service().updateMine(business,
                new UpdateCommand("Whatever", null, null, null)))
                .isInstanceOf(BusinessProfileNotFoundException.class);
    }

    @Test
    void updateMine_duplicateTaxCodeBlocked() {
        BusinessProfile target = repository.save(BusinessProfile.create("Target", "0101", null, null, NOW));
        repository.save(BusinessProfile.create("Owner", "9999", null, null, NOW));
        Actor business = new Actor(UUID.randomUUID(), UserRole.BUSINESS, target.getId());

        assertThatThrownBy(() -> service().updateMine(business,
                new UpdateCommand(null, "9999", null, null)))
                .isInstanceOf(TaxCodeAlreadyUsedException.class);
    }

    @Test
    void reviewFlow_recordsAuditAndAllowsResubmit() {
        Actor businessWithoutTenant = new Actor(UUID.randomUUID(), UserRole.BUSINESS, null);
        BusinessProfile profile = service().create(businessWithoutTenant, COMMAND);
        Actor admin = new Actor(UUID.randomUUID(), UserRole.ADMIN, null);

        BusinessProfile rejected = service().reject(admin, profile.getId(), "Fix address");
        assertThat(rejected.getReviewStatus()).isEqualTo(BusinessReviewStatus.REJECTED);

        service().update(admin, profile.getId(), new UpdateCommand(null, null, null, "New address"));
        Actor business = new Actor(UUID.randomUUID(), UserRole.BUSINESS, profile.getId());
        BusinessProfile submitted = service().submitMine(business);
        assertThat(submitted.getReviewStatus()).isEqualTo(BusinessReviewStatus.PENDING);
        BusinessProfile approved = service().approve(admin, profile.getId());

        assertThat(approved.getReviewStatus()).isEqualTo(BusinessReviewStatus.APPROVED);
        assertThat(auditLog.logs).extracting(BusinessAuditLog::getEventType)
                .contains(BusinessAuditEventType.PROFILE_REJECTED,
                        BusinessAuditEventType.PROFILE_SUBMITTED,
                        BusinessAuditEventType.PROFILE_APPROVED);
        BusinessAuditLog submitLog = auditLog.logs.stream()
                .filter(log -> log.getEventType() == BusinessAuditEventType.PROFILE_SUBMITTED)
                .findFirst().orElseThrow();
        assertThat(submitLog.getActorId()).isEqualTo(business.userId());
        assertThat(submitLog.getStatusFrom()).isEqualTo("REJECTED");
        assertThat(submitLog.getStatusTo()).isEqualTo("PENDING");
    }

    @Test
    void submitMine_businessOwnProfile_rejectedToPending() {
        BusinessProfile profile = repository.save(BusinessProfile.create("Biz", null, null, null, NOW));
        Actor admin = new Actor(UUID.randomUUID(), UserRole.ADMIN, null);
        service().reject(admin, profile.getId(), "Fix address");
        Actor business = new Actor(UUID.randomUUID(), UserRole.BUSINESS, profile.getId());

        BusinessProfile submitted = service().submitMine(business);

        assertThat(submitted.getReviewStatus()).isEqualTo(BusinessReviewStatus.PENDING);
        assertThat(submitted.getRejectionReason()).isNull();
    }

    @Test
    void submitMine_pendingProfile_stateConflict() {
        BusinessProfile profile = repository.save(BusinessProfile.create("Biz", null, null, null, NOW));
        Actor business = new Actor(UUID.randomUUID(), UserRole.BUSINESS, profile.getId());

        assertThatThrownBy(() -> service().submitMine(business))
                .isInstanceOf(ReviewStateConflictException.class);
    }

    @Test
    void submitMine_noTenant_notFound() {
        Actor business = new Actor(UUID.randomUUID(), UserRole.BUSINESS, null);

        assertThatThrownBy(() -> service().submitMine(business))
                .isInstanceOf(BusinessProfileNotFoundException.class);
    }

    @Test
    void nonAdminCannotReview() {
        BusinessProfile profile = repository.save(BusinessProfile.create("Biz", null, null, null, NOW));
        Actor business = new Actor(UUID.randomUUID(), UserRole.BUSINESS, profile.getId());

        assertThatThrownBy(() -> service().approve(business, profile.getId()))
                .isInstanceOf(OperationNotPermittedException.class);
        assertThatThrownBy(() -> service().reject(business, profile.getId(), "nope"))
                .isInstanceOf(OperationNotPermittedException.class);
    }

    @Test
    void update_adminCanUpdateRejectedAndApprovedProfiles() {
        Actor admin = new Actor(UUID.randomUUID(), UserRole.ADMIN, null);
        BusinessProfile rejected = repository.save(BusinessProfile.create("Rejected", null, null, null, NOW));
        service().reject(admin, rejected.getId(), "Fix it");
        BusinessProfile updatedRejected = service().update(admin, rejected.getId(),
                new UpdateCommand("Rejected Fixed", null, null, null));

        BusinessProfile approved = repository.save(BusinessProfile.create("Approved", null, null, null, NOW));
        service().approve(admin, approved.getId());
        BusinessProfile updatedApproved = service().update(admin, approved.getId(),
                new UpdateCommand("Approved Fixed", null, null, null));

        assertThat(updatedRejected.getCompanyName()).isEqualTo("Rejected Fixed");
        assertThat(updatedRejected.getReviewStatus()).isEqualTo(BusinessReviewStatus.REJECTED);
        assertThat(updatedApproved.getCompanyName()).isEqualTo("Approved Fixed");
        assertThat(updatedApproved.getReviewStatus()).isEqualTo(BusinessReviewStatus.APPROVED);
    }

    @Test
    void create_duplicateTaxCode_isRejected() {
        Actor business = new Actor(UUID.randomUUID(), UserRole.BUSINESS, null);
        service().create(business, COMMAND);

        assertThatThrownBy(() -> service().create(business,
                new CreateCommand("Biz Co 2", COMMAND.taxCode(), null, null)))
                .isInstanceOf(TaxCodeAlreadyUsedException.class);
    }

    @Test
    void create_nullTaxCode_allowedManyTimes() {
        Actor business = new Actor(UUID.randomUUID(), UserRole.BUSINESS, null);

        service().create(business, new CreateCommand("A", null, null, null));
        service().create(business, new CreateCommand("B", null, null, null));

        assertThat(repository.findAll()).hasSize(2);
    }

    @Test
    void update_taxCodeTakenByOther_isRejected() {
        Actor admin = new Actor(UUID.randomUUID(), UserRole.ADMIN, null);
        repository.save(BusinessProfile.create("Owner", "0999", null, null, NOW));
        BusinessProfile target = repository.save(BusinessProfile.create("Target", "0001", null, null, NOW));

        assertThatThrownBy(() -> service().update(admin, target.getId(),
                new UpdateCommand(null, "0999", null, null)))
                .isInstanceOf(TaxCodeAlreadyUsedException.class);
    }

    @Test
    void update_keepingOwnTaxCode_isAllowed() {
        Actor admin = new Actor(UUID.randomUUID(), UserRole.ADMIN, null);
        BusinessProfile profile = repository.save(BusinessProfile.create("Biz", "0123", null, null, NOW));

        BusinessProfile updated = service().update(admin, profile.getId(),
                new UpdateCommand(null, "0123", null, null));

        assertThat(updated.getTaxCode()).isEqualTo("0123");
    }

    private static final class InMemoryRepository implements BusinessProfileRepositoryPort {

        private final Map<UUID, BusinessProfile> store = new LinkedHashMap<>();

        @Override
        public BusinessProfile save(BusinessProfile profile) {
            store.put(profile.getId(), profile);
            return profile;
        }

        @Override
        public Optional<BusinessProfile> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<BusinessProfile> findByTaxCode(String taxCode) {
            if (taxCode == null) {
                return Optional.empty();
            }
            return store.values().stream()
                    .filter(profile -> Objects.equals(profile.getTaxCode(), taxCode))
                    .findFirst();
        }

        @Override
        public Optional<BusinessProfile> findByCode(String code) {
            if (code == null) {
                return Optional.empty();
            }
            return store.values().stream()
                    .filter(profile -> Objects.equals(profile.getCode(), code))
                    .findFirst();
        }

        @Override
        public List<BusinessProfile> findAll() {
            return new ArrayList<>(store.values());
        }

        @Override
        public boolean existsById(UUID id) {
            return store.containsKey(id);
        }

        @Override
        public boolean existsByCode(String code) {
            return store.values().stream().anyMatch(p -> Objects.equals(p.getCode(), code));
        }

        @Override
        public void deleteById(UUID id) {
            store.remove(id);
        }
    }

    private static final class RecordingIdentityLink implements IdentityLinkPort {

        private UUID linkedUserId;
        private UUID linkedProfileId;
        private boolean fail;

        @Override
        public void linkCaller(UUID callerUserId, UUID businessProfileId) {
            if (fail) {
                throw new IdentityLinkException("identity-service unavailable");
            }
            this.linkedUserId = callerUserId;
            this.linkedProfileId = businessProfileId;
        }
    }

    private static final class FakeAuditLog implements BusinessAuditLogPort {
        final java.util.ArrayList<BusinessAuditLog> logs = new java.util.ArrayList<>();
        @Override public void append(BusinessAuditLog log) { logs.add(log); }
    }

    private static final class RecordingEventPublisher implements DomainEventPublisher {
        final List<Object> events = new ArrayList<>();
        @Override public void publish(Object event) { events.add(event); }
    }

    @Test
    void approve_chuaCoGiayChungNhanDuocDuyet_bichan() {
        allCertificatesApproved = false;
        BusinessProfile profile = repository.save(BusinessProfile.create("Biz", null, null, null, NOW));
        Actor admin = new Actor(UUID.randomUUID(), UserRole.ADMIN, null);

        assertThatThrownBy(() -> service().approve(admin, profile.getId()))
                .isInstanceOf(DomainRuleViolationException.class);
        assertThat(repository.findById(profile.getId()).orElseThrow().getReviewStatus())
                .isEqualTo(BusinessReviewStatus.PENDING);

        approvedCertificateOf.add(profile.getId());
        assertThat(service().approve(admin, profile.getId()).getReviewStatus())
                .isEqualTo(BusinessReviewStatus.APPROVED);
    }

}

