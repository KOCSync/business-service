package com.influencer.business.reviewoutbox;

import com.influencer.business.infra.persistence.entity.BusinessProfileReviewOutboxJpaEntity;
import com.influencer.business.infra.persistence.repository.BusinessProfileReviewOutboxJpaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Kiem thu cam ket publisher (mot kenh Kafka): send() thanh cong moi danh
 * dau published; loi giua lo thi dung lo, khong danh dau — chu ky sau gui lai.
 */
class BusinessProfileReviewOutboxPublisherTest {
    private final BusinessProfileReviewOutboxJpaRepository repository =
            mock(BusinessProfileReviewOutboxJpaRepository.class);
    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
    private final BusinessProfileReviewOutboxPublisher publisher =
            new BusinessProfileReviewOutboxPublisher(repository, kafka);

    @Test
    void kafkaLoi_dungLo_vaKhongDanhDau() {
        when(repository.claimPendingBatch())
                .thenReturn(List.of(event("APPROVED", "{}"), event("REJECTED", "{}")));
        when(kafka.send(anyString(), anyString(), anyString()))
                .thenAnswer(inv -> CompletableFuture.failedFuture(new RuntimeException("kafka down")));

        publisher.publishPending();

        // fail o event dau -> dung lo: khong send lan 2, khong save published
        verify(kafka, times(1)).send(anyString(), anyString(), anyString());
        verify(repository, never()).save(any());
    }

    @Test
    void kafkaThanhCong_duocDanhDauPublished() {
        BusinessProfileReviewOutboxJpaEntity event = event("APPROVED", "{\"decision\":\"APPROVED\"}");
        when(repository.claimPendingBatch()).thenReturn(List.of(event));
        when(kafka.send(anyString(), anyString(), anyString()))
                .thenAnswer(inv -> CompletableFuture.completedFuture(null));

        publisher.publishPending();

        verify(kafka).send("business.profile.reviewed", event.getBusinessId().toString(),
                event.getPayload());
        verify(repository).save(event);
    }

    @Test
    void chuKySau_guiLaiCungEventId() {
        BusinessProfileReviewOutboxJpaEntity event = event("APPROVED", "{}");
        when(repository.claimPendingBatch())
                .thenReturn(List.of(event))
                .thenReturn(List.of(event));
        when(kafka.send(anyString(), anyString(), anyString()))
                .thenAnswer(inv -> CompletableFuture.failedFuture(new RuntimeException("kafka down")))
                .thenAnswer(inv -> CompletableFuture.completedFuture(null));

        publisher.publishPending();
        publisher.publishPending();

        // ca hai ky gui cung event — consumer dedupe theo eventId chan trung xu ly
        verify(kafka, times(2)).send(anyString(), anyString(), anyString());
        verify(repository).save(event);
    }

    private BusinessProfileReviewOutboxJpaEntity event(String decision, String payload) {
        return BusinessProfileReviewOutboxJpaEntity.of(
                UUID.randomUUID(), UUID.randomUUID(), decision, payload, Instant.now());
    }
}
