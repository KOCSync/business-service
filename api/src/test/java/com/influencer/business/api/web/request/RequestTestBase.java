package com.influencer.business.api.web.request;

import com.influencer.business.api.security.SecurityConfig;
import com.influencer.business.core.application.port.in.GetBusinessProfileQuery;
import com.influencer.business.core.application.port.in.ManageBusinessProfileUseCase;
import com.influencer.business.core.application.port.in.ManageCertificateUseCase;
import com.influencer.business.core.application.port.in.ReviewCertificateUseCase;
import com.influencer.business.core.application.port.out.BusinessAuditLogPort;
import com.influencer.business.core.application.port.out.CertificateRepositoryPort;
import com.influencer.business.core.application.port.out.FileStoragePort;
import com.influencer.business.core.application.port.out.IdentityStatusPort;
import com.influencer.business.core.application.port.out.UploadFilePort;
import com.influencer.business.core.application.service.CertificateService;
import com.influencer.business.core.domain.model.BusinessProfile;
import com.influencer.business.core.domain.model.BusinessReviewStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

/**
 * Nền chung cho test dữ liệu request đầu vào: slice WebMvc + SecurityConfig thật
 * (401/403 theo filter chain + @PreAuthorize), use case/port mock bằng Mockito.
 *
 * <p>ManageCertificateUseCase dùng {@link CertificateService} THẬT (port mock) để kiểm guard
 * thiếu file / quá 5MB / thiếu tên; {@link FileStoragePort} là mock → không ghi file ra đĩa.</p>
 */
@WebMvcTest
@Import({SecurityConfig.class, RequestTestBase.CertificateServiceConfig.class})
@TestPropertySource(properties = {
        "app.security.jwk-set-uri=http://localhost:0/.well-known/jwks.json",
        "app.security.allowed-origins=http://localhost:3000",
        "app.internal.secret=" + RequestTestBase.INTERNAL_SECRET,
        "app.rate-limit.enabled=false"
})
abstract class RequestTestBase {

    /** Giá trị giả chỉ dùng trong test (≥16 ký tự theo BusinessInternalProperties). */
    static final String INTERNAL_SECRET = "unit-test-internal-value-0001";
    static final Instant NOW = Instant.parse("2026-12-31T10:00:00Z");

    static final UUID USER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    static final UUID TENANT_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    static final UUID PROFILE_ID = TENANT_ID;

    @Autowired
    MockMvc mvc;

    @MockitoBean
    ManageBusinessProfileUseCase manageProfile;
    @MockitoBean
    GetBusinessProfileQuery profileQuery;
    @MockitoBean
    ReviewCertificateUseCase reviewCertificate;
    @MockitoBean
    FileStoragePort fileStorage;
    @MockitoBean
    UploadFilePort uploadFiles;
    @MockitoBean
    CertificateRepositoryPort certificateRepository;
    @MockitoBean
    BusinessAuditLogPort auditLog;
    @MockitoBean
    IdentityStatusPort identityStatus;

    @TestConfiguration
    static class CertificateServiceConfig {
        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }

        @Bean
        ManageCertificateUseCase manageCertificateUseCase(CertificateRepositoryPort repository,
                                                          FileStoragePort storage,
                                                          BusinessAuditLogPort audit,
                                                          Clock clock,
                                                          UploadFilePort uploads) {
            return new CertificateService(repository, storage, audit, clock, uploads);
        }
    }

    // ---- JWT giả (spring-security-test, không gọi JWKS) ----

    static JwtRequestPostProcessor token(String role, UUID tenant) {
        return jwt().jwt(j -> {
                    j.subject(USER_ID.toString()).claim("role", role).claim("email", "owner@example.test");
                    if (tenant != null) {
                        j.claim("business_profile_id", tenant.toString());
                    }
                })
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    static JwtRequestPostProcessor business() {
        return token("BUSINESS", TENANT_ID);
    }

    static JwtRequestPostProcessor businessWithoutTenant() {
        return token("BUSINESS", null);
    }

    static JwtRequestPostProcessor admin() {
        return token("ADMIN", null);
    }

    static JwtRequestPostProcessor moderator() {
        return token("MODERATOR", null);
    }

    static JwtRequestPostProcessor koc() {
        return token("KOC", null);
    }

    static BusinessProfile profile() {
        return BusinessProfile.restore(PROFILE_ID, "BSN000001", "Công ty A", "0101234567", "Mỹ phẩm",
                "Hà Nội", BusinessReviewStatus.PENDING, null, null, null, NOW, NOW, 0L);
    }

    static String repeat(char c, int n) {
        return String.valueOf(c).repeat(n);
    }
}
