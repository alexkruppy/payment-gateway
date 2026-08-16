package com.alexkruppy.gateway.infrastructure.webhooks;

import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

@Component
public class WebhookVerifier {

    /**
     * The mock PSP signs with {@code Base64(HMAC-SHA256(secret, rawBody))}.
     * Comparison is constant-time to avoid timing attacks on the signature.
     */
    public boolean verify(String secret, String rawBody, String signature) {
        if (secret == null || signature == null) {
            return false;
        }
        byte[] expected = hmac(secret, rawBody.getBytes(StandardCharsets.UTF_8));
        byte[] provided;
        try {
            provided = Base64.getDecoder().decode(signature);
        } catch (IllegalArgumentException e) {
            return false;
        }
        return MessageDigest.isEqual(expected, provided);
    }

    private static byte[] hmac(String secret, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return mac.doFinal(body);
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 unavailable", e);
        }
    }
}
