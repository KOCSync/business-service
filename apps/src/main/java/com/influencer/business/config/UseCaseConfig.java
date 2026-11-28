package com.influencer.business.config;

import com.influencer.business.core.application.port.in.ManageCertificateUseCase;
import com.influencer.business.core.application.port.in.ReviewCertificateUseCase;
import com.influencer.business.core.application.port.out.BusinessAuditLogPort;
import com.influencer.business.core.application.port.out.BusinessNotificationPort;
import com.influencer.business.core.application.port.out.BusinessProfileRepositoryPort;
import com.influencer.business.core.application.port.out.DomainEventPublisher;
import com.influencer.business.core.application.port.out.CertificateRepositoryPort;
import com.influencer.business.core.application.port.out.FileStoragePort;
import com.influencer.business.core.application.port.out.IdentityLinkPort;
import com.influencer.business.core.application.service.BusinessProfileManagementService;
import com.influencer.business.core.application.service.BusinessProfileQueryService;
import com.influencer.business.core.application.service.CertificateService;
import com.influencer.business.core.application.service.ReviewCertificateService;
import com.influencer.business.infra.messaging.NotificationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import java.time.Clock;

/**
 * Wiring cho application layer - l?p service trong core kh�ng ph? thu?c Spring,
 * n�n du?c khai b�o bean ? d�y (kh?p c�ch l�m c?a identity-service hexagonal).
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
            BusinessAuditLogPort auditLog,
            DomainEventPublisher eventPublisher,
            Clock clock,
            CertificateRepositoryPort certificateRepository) {
        return new BusinessProfileManagementService(repository, identityLinkPort, auditLog,
                eventPublisher, clock, certificateRepository);
    }

    /** F15: đơn vị gửi email là notification-service (8089, SEC-10). */
    @Bean
    BusinessNotificationPort businessNotificationPort(RestClient.Builder restClientBuilder,
                                                      NotificationProperties notificationProperties) {
        return new com.influencer.business.infra.messaging.NotificationRestClientAdapter(
                restClientBuilder, notificationProperties);
    }

    @Bean
    BusinessProfileQueryService businessProfileQueryService(BusinessProfileRepositoryPort repository) {
        return new BusinessProfileQueryService(repository);
    }

    @Bean
    ManageCertificateUseCase certificateService(CertificateRepositoryPort certificateRepository,
                                                FileStoragePort fileStorage,
                                                BusinessAuditLogPort auditLog,
                                                Clock clock,
                                                com.influencer.business.core.application.port.out.UploadFilePort uploadFiles) {
        return new CertificateService(certificateRepository, fileStorage, auditLog, clock, uploadFiles);
    }

    @Bean
    ReviewCertificateUseCase reviewCertificateService(CertificateRepositoryPort certificateRepository,
                                                      BusinessAuditLogPort auditLog) {
        return new ReviewCertificateService(certificateRepository, auditLog);
    }
}
