package com.influencer.business.api.security;

import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

/** Đọc userId từ claim {@code sub} của JWT do identity-service cấp. */
public final class JwtSubjects {

    private JwtSubjects() {
    }

    /** @throws InvalidTokenSubjectException nếu thiếu {@code sub} hoặc không phải UUID (→ 401). */
    public static UUID userId(Jwt jwt) {
        String subject = jwt == null ? null : jwt.getSubject();
        if (subject == null || subject.isBlank()) {
            throw new InvalidTokenSubjectException("Token thiếu subject");
        }
        try {
            return UUID.fromString(subject);
        } catch (IllegalArgumentException e) {
            throw new InvalidTokenSubjectException("Token subject không hợp lệ");
        }
    }
}
