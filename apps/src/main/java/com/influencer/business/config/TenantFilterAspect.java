package com.influencer.business.config;

import com.influencer.business.api.security.TokenClaims;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.hibernate.Session;
import org.hibernate.Filter;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Tenant isolation A1 — TỰ ĐỘNG bật Hibernate Filter "tenantFilter" trước mọi
 * query certificate: WHERE business_profile_id = :tenantId.
 *
 * <p>Nguồn tenant = claim {@code business_profile_id} trong JWT đã verify
 * (không tin header user gửi lên). Không có claim (ADMIN/KOC) → không bật filter
 * → ADMIN review certificate mọi doanh nghiệp vẫn hoạt động.</p>
 *
 * <p>Pointcut chỉ bao {@code CertificateJpaRepository} — bảng duy nhất có cột
 * tenant. Thêm bảng tenant sau này chỉ cần mở rộng pointcut.</p>
 */
@Aspect
@Component
public class TenantFilterAspect {

    @PersistenceContext
    private EntityManager entityManager;

    @Around("execution(* com.influencer.business.infra.persistence.CertificateJpaRepository.*(..))")
    public Object enableTenantFilter(ProceedingJoinPoint pjp) throws Throwable {
        UUID tenantId = currentTenantId();
        if (tenantId != null && entityManager.isOpen()) {
            Session session = entityManager.unwrap(Session.class);
            if (session.getEnabledFilter("tenantFilter") == null) {
                Filter filter = session.enableFilter("tenantFilter");
                filter.setParameter("tenantId", tenantId);
            }
        }
        return pjp.proceed();
    }

    /** Tenant lấy từ JWT (đã verify chữ ký) — null nếu không có claim. */
    private static UUID currentTenantId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt) {
            String tenant = jwt.getClaimAsString(TokenClaims.BUSINESS_PROFILE_ID);
            if (tenant != null && !tenant.isBlank()) {
                try {
                    return UUID.fromString(tenant);
                } catch (IllegalArgumentException ignored) {
                    return null;
                }
            }
        }
        return null;
    }
}
