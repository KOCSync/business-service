package com.influencer.business.api.security;

/** Tên claim trong JWT do identity-service cấp. */
public final class TokenClaims {

    public static final String ROLE = "role";
    public static final String EMAIL = "email";
    public static final String BUSINESS_PROFILE_ID = "business_profile_id";

    private TokenClaims() {
    }
}
