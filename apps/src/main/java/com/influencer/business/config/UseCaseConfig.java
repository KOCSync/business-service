package com.influencer.business.config;

import com.influencer.business.core.application.port.out.BusinessProfileRepositoryPort;
import com.influencer.business.core.application.port.out.IdentityLinkPort;
import com.influencer.business.core.application.service.BusinessProfileManagementService;
import com.influencer.business.core.application.service.BusinessProfileQueryService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Wiring cho application layer — lớp service trong core không phụ thuộc Spring,
 * nên được khai báo bean ở đây (khớp cách làm của identity-service hexagonal).
 */
@Configuration
public class UseCaseConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    BusinessProfileManagementService businessProfileManagementService(
            BusinessProfileRepositoryPort repository,
            IdentityLinkPort identityLinkPort,
            Clock clock) {
        return new BusinessProfileManagementService(repository, identityLinkPort, clock);
    }

    @Bean
    BusinessProfileQueryService businessProfileQueryService(BusinessProfileRepositoryPort repository) {
        return new BusinessProfileQueryService(repository);
    }
}