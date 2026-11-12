package com.influencer.business.core.application.port.out;

/**
 * Port phát hành sự kiện domain (outbound). Core giữ thuần — infra (apps)
 * sẽ dùng ApplicationEventPublisher của Spring để phát; listener AFTER_COMMIT
 * nằm ở infra, nên email chỉ đi khi DB commit thành công.
 */
public interface DomainEventPublisher {

    void publish(Object event);
}
