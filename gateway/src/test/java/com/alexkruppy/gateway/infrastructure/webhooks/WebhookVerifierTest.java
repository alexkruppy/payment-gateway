package com.alexkruppy.gateway.infrastructure.webhooks;

import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

class WebhookVerifierTest {

    private final WebhookVerifier verifier = new WebhookVerifier();

    @Test
    void acceptsValidSignature() {
        String body = "{\"type\":\"payment.authorized\"}";
        String signature = sign("top-secret", body);

        assertThat(verifier.verify("top-secret", body, signature)).isTrue();
    }

    @Test
    void rejectsWrongSecret() {
        String body = "{\"type\":\"payment.authorized\"}";

        assertThat(verifier.verify("wrong-secret", body, sign("top-secret", body))).isFalse();
    }

    @Test
    void rejectsTamperedBody() {
        String body = "{\"type\":\"payment.authorized\"}";
        String signature = sign("top-secret", body);

        assertThat(verifier.verify("top-secret", body + " ", signature)).isFalse();
    }

    @Test
    void rejectsMissingSignature() {
        assertThat(verifier.verify("top-secret", "{}", null)).isFalse();
        assertThat(verifier.verify("top-secret", "{}", "not-base64!")).isFalse();
    }

    static String sign(String secret, String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getEncoder().encodeToString(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
