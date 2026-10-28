package com.influencer.business.config;

import com.influencer.business.core.application.port.in.ManageCertificateUseCase;
import com.influencer.business.core.application.port.in.ReviewCertificateUseCase;
import com.influencer.business.core.application.port.out.BusinessAuditLogPort;
import com.influencer.business.core.application.port.out.BusinessProfileRepositoryPort;
import com.influencer.business.core.application.port.out.CertificateRepositoryPort;
import com.influencer.business.core.application.port.out.FileStoragePort;
import com.influencer.business.core.application.port.out.IdentityLinkPort;
import com.influencer.business.core.application.service.BusinessProfileManagementService;
import com.influencer.business.core.application.service.BusinessProfileQueryService;
import com.influencer.business.core.application.service.CertificateService;
import com.influencer.business.core.application.service.ReviewCertificateService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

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
            Clock clock) {
        return new BusinessProfileManagementService(repository, identityLinkPort, auditLog, clock);
    }

    @Bean
    BusinessProfileQueryService businessProfileQueryService(BusinessProfileRepositoryPort repository) {
        return new BusinessProfileQueryService(repository);
    }

    @Bean
    ManageCertificateUseCase certificateService(CertificateRepositoryPort certificateRepository,
                                                FileStoragePort fileStorage,
                                                BusinessAuditLogPort auditLog,
                                                Clock clock) {
        return new CertificateService(certificateRepository, fileStorage, auditLog, clock);
    }

    @Bean
    ReviewCertificateUseCase reviewCertificateService(CertificateRepositoryPort certificateRepository,
                                                      BusinessAuditLogPort auditLog) {
        return new ReviewCertificateService(certificateRepository, auditLog);
    }
}
