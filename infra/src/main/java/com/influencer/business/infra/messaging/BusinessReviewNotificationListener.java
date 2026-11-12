package com.influencer.business.infra.messaging;

import com.influencer.business.core.application.port.out.BusinessNotificationPort;
import com.influencer.business.core.domain.event.BusinessProfileApprovedEvent;
import com.influencer.business.core.domain.event.BusinessProfileRejectedEvent;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

/**
 * Gửi email duyệt/từ chối hồ sơ doanh nghiệp (F15) SAU khi transaction của
 * business-service commit thành công (AFTER_COMMIT) — đúng nghĩa async theo
 * các buổi họp: lỗi notification không được rollback DB hay bật vào response
 * Admin. Hồ sơ cũ (owner null, trước migration 010): bỏ qua + log, không
 * backfill. Idempotent theo key businessId|status|reviewedAt trong memory
 * (đồ án single instance, chấp nhận mất dedupe khi restart).
 */
@ConditionalOnProperty(name = "app.profile-review.rest-enabled",
        havingValue = "true", matchIfMissing = true)
@Component
public class BusinessReviewNotificationListener {

    private static final Logger LOG = Logger.getLogger(BusinessReviewNotificationListener.class.getName());

    private final BusinessNotificationPort notificationPort;
    private final Set<String> processedKeys = ConcurrentHashMap.newKeySet();

    public BusinessReviewNotificationListener(BusinessNotificationPort notificationPort) {
        this.notificationPort = notificationPort;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onApproved(BusinessProfileApprovedEvent event) {
        String key = key(event.businessId(), "APPROVED", event.reviewedAt());
        if (event.ownerUserId() == null) {
            LOG.warning("Bỏ qua email duyệt hồ sơ " + event.businessId()
                    + " — không có owner (hồ sơ cũ trước migration 010)");
            return;
        }
        if (!processedKeys.add(key)) {
            LOG.info("Bỏ qua email trùng " + key);
            return;
        }
        notificationPort.notifyProfileApproved(event.ownerUserId(), event.ownerEmail(),
                event.companyName());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRejected(BusinessProfileRejectedEvent event) {
        String key = key(event.businessId(), "REJECTED", event.reviewedAt());
        if (event.ownerUserId() == null) {
            LOG.warning("Bỏ qua email từ chối hồ sơ " + event.businessId()
                    + " — không có owner (hồ sơ cũ trước migration 010)");
            return;
        }
        if (!processedKeys.add(key)) {
            LOG.info("Bỏ qua email trùng " + key);
            return;
        }
        notificationPort.notifyProfileRejected(event.ownerUserId(), event.ownerEmail(),
                event.companyName(), event.reason());
    }

    private static String key(java.util.UUID businessId, String status, Instant reviewedAt) {
        return businessId + "|" + status + "|" + reviewedAt;
    }
}
