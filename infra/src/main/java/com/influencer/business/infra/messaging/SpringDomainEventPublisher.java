package com.influencer.business.infra.messaging;

import com.influencer.business.core.application.port.out.DomainEventPublisher;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * Adapter outbound cho {@link DomainEventPublisher}: phát sự kiện domain qua
 * cơ chế event của Spring. Listener dùng sự kiện này để gửi email sau khi
 * DB commit thành công là {@code BusinessReviewNotificationListener} (AFTER_COMMIT).
 */
@Component
public class SpringDomainEventPublisher implements DomainEventPublisher {

    private final ApplicationEventPublisher publisher;

    public SpringDomainEventPublisher(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    @Override
    public void publish(Object event) {
        publisher.publishEvent(event);
    }
}
