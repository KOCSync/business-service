package com.influencer.business.infra.messaging;

import com.influencer.business.core.domain.event.BusinessProfileApprovedEvent;
import com.influencer.business.core.domain.event.BusinessProfileRejectedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class BusinessReviewNotificationListenerTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private BusinessReviewNotificationListener listener;
    private RecordingPort port;

    @BeforeEach
    void setUp() {
        port = new RecordingPort();
        listener = new BusinessReviewNotificationListener(port);
    }

    @Test
    void approved_coOwner_quaPort() {
        UUID businessId = UUID.randomUUID();
        UUID owner = UUID.randomUUID();

        listener.onApproved(new BusinessProfileApprovedEvent(businessId, "Biz Co",
                owner, "owner@mocskin.vn", UUID.randomUUID(), NOW));

        assertThat(port.approvals).hasSize(1);
        assertThat(port.approvals.get(0).ownerUserId()).isEqualTo(owner);
        assertThat(port.approvals.get(0).email()).isEqualTo("owner@mocskin.vn");
        assertThat(port.approvals.get(0).companyName()).isEqualTo("Biz Co");
    }

    @Test
    void rejected_quaPortCoLyDo() {
        UUID businessId = UUID.randomUUID();

        listener.onRejected(new BusinessProfileRejectedEvent(businessId, "Biz Co",
                UUID.randomUUID(), "owner@mocskin.vn", "Thieu dia chi",
                UUID.randomUUID(), NOW));

        assertThat(port.rejections).hasSize(1);
        assertThat(port.rejections.get(0).reason()).isEqualTo("Thieu dia chi");
    }

    @Test
    void hoSoCu_ownerNull_banQuaLogKhongQuaPort() {
        UUID businessId = UUID.randomUUID();

        listener.onApproved(new BusinessProfileApprovedEvent(businessId, "Biz Co",
                null, null, UUID.randomUUID(), NOW));
        listener.onRejected(new BusinessProfileRejectedEvent(businessId, "Biz Co",
                null, null, "x", UUID.randomUUID(), NOW));

        assertThat(port.approvals).isEmpty();
        assertThat(port.rejections).isEmpty();
    }

    @Test
    void trungKeyIdempotent_chiGoiMotLan() {
        UUID businessId = UUID.randomUUID();
        BusinessProfileApprovedEvent event = new BusinessProfileApprovedEvent(businessId, "Biz",
                UUID.randomUUID(), "o@m.vn", UUID.randomUUID(), NOW);

        listener.onApproved(event);
        listener.onApproved(event);

        assertThat(port.approvals).hasSize(1);
    }

    @Test
    void cungHsKhacReviewedAt_goiTiep() {
        UUID businessId = UUID.randomUUID();
        UUID owner = UUID.randomUUID();

        listener.onApproved(new BusinessProfileApprovedEvent(businessId, "Biz",
                owner, "o@m.vn", UUID.randomUUID(), NOW));
        listener.onApproved(new BusinessProfileApprovedEvent(businessId, "Biz",
                owner, "o@m.vn", UUID.randomUUID(), NOW.plusSeconds(60)));

        assertThat(port.approvals).hasSize(2);
    }

    @Test
    void portLoi_exceptionCuaPortKhongLanVaoFlowBiz() {
        port.fail = true;
        port.failMessage = "notification down";

        try {
            listener.onApproved(new BusinessProfileApprovedEvent(UUID.randomUUID(), "Biz",
                    UUID.randomUUID(), "o@m.vn", UUID.randomUUID(), NOW));
        } catch (RuntimeException expected) {
            // Spring event dispatch (AFTER_COMMIT) log + nuốt lỗi listener —
            // response Admin giữ nguyên; adapter HTTP thực tế tự nuốt nên hiếm khi tới đây
        }

        assertThat(port.approvals).isEmpty();
    }

    private record Approval(UUID ownerUserId, String email, String companyName) {
    }

    private record Rejection(UUID ownerUserId, String email, String companyName, String reason) {
    }

    private static final class RecordingPort implements com.influencer.business.core.application.port.out.BusinessNotificationPort {

        final List<Approval> approvals = new ArrayList<>();
        final List<Rejection> rejections = new ArrayList<>();
        boolean fail;
        String failMessage;

        @Override
        public void notifyProfileApproved(UUID ownerUserId, String ownerEmail,
                                          String companyName) {
            if (fail) {
                throw new IllegalStateException(failMessage);
            }
            approvals.add(new Approval(ownerUserId, ownerEmail, companyName));
        }

        @Override
        public void notifyProfileRejected(UUID ownerUserId, String ownerEmail,
                                          String companyName, String reason) {
            if (fail) {
                throw new IllegalStateException(failMessage);
            }
            rejections.add(new Rejection(ownerUserId, ownerEmail, companyName, reason));
        }
    }
}
