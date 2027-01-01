package com.influencer.business.api.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.Map;

/**
 * Cau hinh rate limit (Bucket4j) — chi ap dung cho POST/PUT (GET khong can).
 *
 * <pre>
 * app.rate-limit:
 *   enabled: true
 *   default-limit:            # POST/PUT khong match rule nao
 *     capacity: 30
 *     period: 1m              # day du capacity sau moi period
 *   rules:                    # thu tu tu yml = thu tu match (LinkedHashMap)
 *     certificate-upload:
 *       match: POST /api/v1/businesses/certificates/from-upload
 *       limit: { capacity: 10, period: 2m }
 * </pre>
 *
 * <p>Bucket in-memory (ConcurrentHashMap) — phu hop single-instance;
 * khi scale ra nhieu replica thi doi sang Redis-backed Bucket4j.</p>
 */
@ConfigurationProperties(prefix = "app.rate-limit")
public record RateLimitProperties(
        boolean enabled,
        Map<String, Rule> rules,
        Limit defaultLimit) {

    public RateLimitProperties {
        if (rules == null) {
            rules = Map.of();
        }
        if (defaultLimit == null) {
            defaultLimit = new Limit(30, Duration.ofMinutes(1));
        }
    }

    /** Gioi han: burst toi da `capacity` token, du capacity tro lai sau `period`. */
    public record Limit(long capacity, Duration period) {

        public Limit {
            if (capacity < 1) {
                capacity = 1;
            }
            if (period == null || period.isZero() || period.isNegative()) {
                period = Duration.ofMinutes(1);
            }
        }
    }

    /**
     * Rule cu the — match dang "&lt;METHOD&gt; &lt;Ant-path&gt;".
     * {@code *} = mot segment (vd: PUT /api/v1/businesses/*).
     */
    public record Rule(String match, Limit limit) {
    }
}
