package com.influencer.business.filereplacedoutbox;

import com.influencer.business.infra.persistence.repository.FileReplacedOutboxJpaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.concurrent.TimeUnit;

/**
 * Publisher outbox thay file giấy chứng nhận — gửi Kafka topic upload.file-replaced, key = entityId
 * (giấy chứng nhận). Giống BusinessProfileReviewOutboxPublisher: send() thành công (get 10s) mới đánh dấu
 * published; lỗi giữa lô thì dừng lô, chu kỳ sau gửi lại (upload-service xử lý idempotent).
 */
@Component
public class FileReplacedOutboxPublisher {
    public static final String KAFKA_TOPIC = "upload.file-replaced";
    private static final Logger log = LoggerFactory.getLogger(FileReplacedOutboxPublisher.class);

    private final FileReplacedOutboxJpaRepository repository;
    private final KafkaTemplate<String, String> kafka;

    public FileReplacedOutboxPublisher(FileReplacedOutboxJpaRepository repository,
                                       KafkaTemplate<String, String> kafka) {
        this.repository = repository;
        this.kafka = kafka;
    }

    @Scheduled(fixedDelayString = "${app.file-replaced-outbox.publish-delay-ms:2000}")
    @Transactional
    public void publishPending() {
        for (var event : repository.claimPendingBatch()) {
            event.markAttempt();
            try {
                kafka.send(KAFKA_TOPIC, event.getEntityId().toString(), event.getPayload())
                        .get(10, TimeUnit.SECONDS);
            } catch (InterruptedException failure) {
                Thread.currentThread().interrupt();
                log.warn("Kafka publish bị ngắt cho event {} — dừng lô, thử lại chu kỳ sau",
                        event.getEventId(), failure);
                return;
            } catch (Exception failure) {
                log.warn("Kafka publish lỗi cho event {} — dừng lô, thử lại chu kỳ sau",
                        event.getEventId(), failure);
                repository.save(event);
                return;
            }
            event.markPublished(Instant.now());
            repository.save(event);
        }
    }
}
