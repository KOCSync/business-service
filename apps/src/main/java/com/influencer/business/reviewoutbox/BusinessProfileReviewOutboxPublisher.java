package com.influencer.business.reviewoutbox;

import com.influencer.business.infra.persistence.repository.BusinessProfileReviewOutboxJpaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.concurrent.TimeUnit;

/**
 * Publisher outbox duyet/tu choi ho so — gui Kafka topic business.profile.reviewed,
 * key = businessId (ordering per doanh nghiep). Cam ket nhu koc-service:
 * Kafka send() thanh cong (get 10s) truoc khi danh dau published; loi giua lo
 * thi dung lo, khong danh dau — chu ky sau gui lai (consumer dedupe theo eventId).
 */
@Component
public class BusinessProfileReviewOutboxPublisher {
    public static final String KAFKA_TOPIC = "business.profile.reviewed";
    private static final Logger log = LoggerFactory.getLogger(BusinessProfileReviewOutboxPublisher.class);

    private final BusinessProfileReviewOutboxJpaRepository repository;
    private final KafkaTemplate<String, String> kafka;

    public BusinessProfileReviewOutboxPublisher(BusinessProfileReviewOutboxJpaRepository repository,
                                                KafkaTemplate<String, String> kafka) {
        this.repository = repository;
        this.kafka = kafka;
    }

    @Scheduled(fixedDelayString = "${app.profile-review-outbox.publish-delay-ms:1000}")
    @Transactional
    public void publishPending() {
        for (var event : repository.claimPendingBatch()) {
            event.markAttempt();
            try {
                kafka.send(KAFKA_TOPIC, event.getBusinessId().toString(), event.getPayload())
                        .get(10, TimeUnit.SECONDS);
            } catch (InterruptedException failure) {
                Thread.currentThread().interrupt();
                log.warn("Kafka publish bi ngat cho event {} — dung lo, thu lai chu ky sau",
                        event.getEventId(), failure);
                return;
            } catch (Exception failure) {
                log.warn("Kafka publish failed cho event {} — dung lo, thu lai chu ky sau",
                        event.getEventId(), failure);
                return;
            }
            event.markPublished(Instant.now());
            repository.save(event);
        }
    }
}
