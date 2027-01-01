package com.influencer.business.api.security;

import com.influencer.business.core.application.port.out.IdentityStatusPort;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Chặn request dùng JWT của account không còn ACTIVE ở identity-service:
 * BANNED (cấm vĩnh viễn) hoặc LOCKED (khoá tạm) — JWT không có cơ chế thu hồi,
 * token cũ còn hạn vẫn sign hợp lệ sau khi account bị chặn.
 *
 * <p>Tra trạng thái hiện hành qua {@link IdentityStatusPort} (cache TTL ngắn bên
 * adapter). Fail-open: khi không xác định được trạng thái (identity lỗi) thì cho
 * qua — chữ ký JWT vẫn hợp lệ; đổi lại là cửa sổ trễ tối đa bằng TTL cache kể từ
 * lúc ban/lock. Token không parse được subject (lạ) cũng cho qua để không 500,
 * các lớp authz phía sau vẫn chốt quyền.</p>
 */
public class UserStatusFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(UserStatusFilter.class);

    /** Trạng thái bị chặn — không cho phép "active" hoặc không xác định được. */
    private static final Set<String> BLOCKED = Set.of("banned", "locked");

    private final IdentityStatusPort statusPort;

    public UserStatusFilter(IdentityStatusPort statusPort) {
        this.statusPort = statusPort;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwtAuth) {
            Optional<String> status = currentStatus(jwtAuth);
            if (status.isPresent() && BLOCKED.contains(status.get())) {
                writeForbidden(response, status.get());
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private Optional<String> currentStatus(JwtAuthenticationToken jwtAuth) {
        String subject = jwtAuth.getToken().getSubject();
        if (subject == null) {
            return Optional.empty();   // thiếu sub — controller trả 401
        }
        try {
            return statusPort.currentStatus(UUID.fromString(subject));
        } catch (IllegalArgumentException e) {
            // subject không phải UUID — token lạ; để các lớp sau xử lý, filter không chặn mù.
            return Optional.empty();
        }
    }

    private void writeForbidden(HttpServletResponse response, String status) throws IOException {
        log.warn("Tu choi request — JWT con han nhung account trang thai '{}' (identity-service)", status);
        String detail = "banned".equals(status)
                ? "Tài khoản đã bị cấm vĩnh viễn"
                : "Tài khoản đang bị khoá";
        byte[] body = ("{\"title\":\"Forbidden\",\"status\":403,\"detail\":\"" + detail + "\"}")
                .getBytes(StandardCharsets.UTF_8);
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getOutputStream().write(body);
    }
}
