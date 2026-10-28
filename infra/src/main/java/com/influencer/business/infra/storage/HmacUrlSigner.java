package com.influencer.business.infra.storage;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;

/**
 * Ký/verify signed URL bằng HMAC-SHA256 (constant-time compare).
 * Payload = "{path}|{epochSeconds}".
 */
public class HmacUrlSigner {

    private final byte[] secret;

    public HmacUrlSigner(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("app.storage.signed-url-secret is required");
        }
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
    }

    public String sign(String path, Instant expiresAt) {
        String payload = path + "|" + expiresAt.getEpochSecond();
        return hmacBase64Url(payload);
    }

    public boolean verify(String path, Instant expiresAt, String signature) {
        if (expiresAt == null || Instant.now().isAfter(expiresAt)) {
            return false;
        }
        String expected = sign(path, expiresAt);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8));
    }

    private String hmacBase64Url(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            byte[] hash = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (Exception e) {
            throw new IllegalStateException("HMAC signing failed", e);
        }
    }
}
