package com.influencer.business.core.application.service;

import com.influencer.business.core.application.port.in.Actor;
import com.influencer.business.core.application.port.in.ManageBusinessProfileUseCase.CreateCommand;
import com.influencer.business.core.application.port.in.ManageBusinessProfileUseCase.UpdateCommand;
import com.influencer.business.core.application.port.out.BusinessAuditLogPort;
import com.influencer.business.core.application.port.out.BusinessProfileRepositoryPort;
import com.influencer.business.core.application.port.out.IdentityLinkPort;
import com.influencer.business.core.domain.exception.IdentityLinkException;
import com.influencer.business.core.domain.exception.OperationNotPermittedException;
import com.influencer.business.core.domain.exception.TaxCodeAlreadyUsedException;
import com.influencer.business.core.domain.model.BusinessAuditEventType;
import com.influencer.business.core.domain.model.BusinessAuditLog;
import com.influencer.business.core.domain.model.BusinessProfile;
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

    private BusinessProfileManagementService service() {
        return new BusinessProfileManagementService(repository, identityLink, auditLog, CLOCK);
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
        Actor business = new Actor(UUID.randomUUID(), UserRole.BUSINESS, UUID.randomUUID());

        service().create(business, COMMAND);

        assertThat(identityLink.linkedProfileId).isNull();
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
    void update_businessTryingOtherTenant_isRejected() {
        Actor business = new Actor(UUID.randomUUID(), UserRole.BUSINESS, UUID.randomUUID());
        UUID someoneElsesProfileId = UUID.randomUUID();

        assertThatThrownBy(() -> service().update(business, someoneElsesProfileId,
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
        public List<BusinessProfile> findAll() {
            return new ArrayList<>(store.values());
        }

        @Override
        public boolean existsById(UUID id) {
            return store.containsKey(id);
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
}
