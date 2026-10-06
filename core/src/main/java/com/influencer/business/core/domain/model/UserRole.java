package com.influencer.business.core.domain.model;

import java.util.Locale;

/** 4 role của hệ thống — khớp ERD (admin/moderator/business/koc). */
public enum UserRole {

    ADMIN, MODERATOR, BUSINESS, KOC;

    /** Nhận claim "role" từ JWT (vd "BUSINESS" hoặc "business"). */
    public static UserRole fromCode(String code) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("role claim is missing");
        }
        return valueOf(code.trim().toUpperCase(Locale.ROOT));
    }
}
