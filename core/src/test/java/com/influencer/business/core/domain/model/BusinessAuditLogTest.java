package com.influencer.business.core.domain.model;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class BusinessAuditLogTest {

    @Test
    void append_ganDayDuCacField() {
        Instant at = Instant.now();
        UUID bizId = UUID.randomUUID();
        UUID entityId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();

        BusinessAuditLog log = BusinessAuditLog.append(bizId, BusinessAuditLog.ENTITY_PROFILE,
                entityId, BusinessAuditEventType.PROFILE_CREATED, null, null,
                actorId, BusinessAuditLog.json("companyName", "Biz Co"), at);

        assertThat(log.getId()).isNotNull();
        assertThat(log.getBusinessId()).isEqualTo(bizId);
        assertThat(log.getEventType()).isEqualTo(BusinessAuditEventType.PROFILE_CREATED);
        assertThat(log.getActorId()).isEqualTo(actorId);
    }

    @Test
    void json_boGiaTriNull() {
        assertThat(BusinessAuditLog.json("a", "b", "c", null)).isEqualTo("{\"a\":\"b\"}");
        assertThat(BusinessAuditLog.json()).isNull();
    }

    @Test
    void append_thieuBatBuoc_throwsNPE() {
        assertThatNullPointerException().isThrownBy(() ->
                BusinessAuditLog.append(null, null, null, null, null, null, null, null, null));
        assertThatNullPointerException().isThrownBy(() ->
                BusinessAuditLog.append(null, "T", null, BusinessAuditEventType.PROFILE_CREATED, null, null, null, null, null));
    }
}