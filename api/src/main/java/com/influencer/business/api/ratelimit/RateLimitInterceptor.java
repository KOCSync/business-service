package com.influencer.business.api.ratelimit;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Rate limit cho POST/PUT — tra 429 (ProblemDetail) khi het token.
 *
 * <p>Key = ten rule + client (JWT subject neu da xac thuc, nguoi lai lay
 * X-Forwarded-For/remoteAddr). GET/khac khong bi anh huong.</p>
 */
public class RateLimitInterceptor implements HandlerInterceptor {

    private final RateLimitProperties properties;
    private final AntPathMatcher pathMatcher = new AntPathMatcher();
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    public RateLimitInterceptor(RateLimitProperties properties) {
        this.properties = properties;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        if (!properties.enabled()) {
            return true;
        }
        String method = request.getMethod();
        if (!HttpMethod.POST.matches(method) && !HttpMethod.PUT.matches(method)) {
            return true;
        }

        Resolved resolved = resolve(method, request.getRequestURI());
        Bucket bucket = buckets.computeIfAbsent(
                resolved.name() + "|" + clientKey(request),
                k -> newBucket(resolved.limit()));

        if (bucket.tryConsume(1)) {
            response.setHeader("X-RateLimit-Limit", String.valueOf(resolved.limit().capacity()));
            response.setHeader("X-RateLimit-Remaining", String.valueOf(bucket.getAvailableTokens()));
            return true;
        }
        reject(response, resolved.limit());
        return false;
    }

    /** Tim rule dau tien match (thu tu yml); khong match -> default-limit. */
    private Resolved resolve(String method, String path) {
        for (Map.Entry<String, RateLimitProperties.Rule> entry : properties.rules().entrySet()) {
            RateLimitProperties.Rule rule = entry.getValue();
            if (rule == null || rule.match() == null || rule.limit() == null) {
                continue;
            }
            String match = rule.match().trim();
            int space = match.indexOf(' ');
            if (space <= 0) {
                continue;
            }
            String ruleMethod = match.substring(0, space);
            String rulePath = match.substring(space + 1);
            if (ruleMethod.equalsIgnoreCase(method) && pathMatcher.match(rulePath, path)) {
                return new Resolved(entry.getKey(), rule.limit());
            }
        }
        return new Resolved("default", properties.defaultLimit());
    }

    /** JWT subject (neu co) -> per-user; nguoi lai -> per-IP. */
    private static String clientKey(HttpServletRequest request) {
        if (request.getUserPrincipal() != null && request.getUserPrincipal().getName() != null
                && !request.getUserPrincipal().getName().isBlank()) {
            return "u:" + request.getUserPrincipal().getName();
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            return "ip:" + (comma > 0 ? forwarded.substring(0, comma).trim() : forwarded.trim());
        }
        return "ip:" + (request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown");
    }

    private static Bucket newBucket(RateLimitProperties.Limit limit) {
        return Bucket.builder()
                .addLimit(Bandwidth.simple(limit.capacity(), limit.period()))
                .build();
    }

    private static void reject(HttpServletResponse response, RateLimitProperties.Limit limit)
            throws IOException {
        long periodSeconds = Math.max(1, limit.period().toSeconds());
        long retryAfter = Math.max(1, (periodSeconds + limit.capacity() - 1) / limit.capacity());
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfter));
        response.setHeader("X-RateLimit-Limit", String.valueOf(limit.capacity()));
        response.setHeader("X-RateLimit-Remaining", "0");
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        // UTF-8 truoc khi getWriter() — nguoi lai ISO-8859-1 lam mojibake tieng Viet.
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"Too Many Requests\","
                + "\"status\":429,\"detail\":\"Vượt quá giới hạn yêu cầu - vui lòng thử lại sau\"}");
    }

    private record Resolved(String name, RateLimitProperties.Limit limit) {
    }
}
