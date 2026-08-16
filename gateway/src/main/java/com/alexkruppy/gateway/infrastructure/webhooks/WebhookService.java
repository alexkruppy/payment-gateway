package com.alexkruppy.gateway.infrastructure.webhooks;

import com.alexkruppy.gateway.application.port.in.ApplyPspResultUseCase;
import com.alexkruppy.gateway.domain.payment.PaymentIntentId;
import com.alexkruppy.gateway.domain.payment.PaymentIntentNotFoundException;
import com.alexkruppy.gateway.domain.payment.PspId;
import com.alexkruppy.gateway.infrastructure.config.GatewayProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Verifies and applies asynchronous PSP notifications. At-least-once delivery
 * is safe because {@link ApplyPspResultUseCase} is idempotent.
 */
@Service
public class WebhookService {

    private static final Logger log = LoggerFactory.getLogger(WebhookService.class);

    private final GatewayProperties properties;
    private final WebhookVerifier verifier;
    private final ApplyPspResultUseCase applyPspResult;
    private final ObjectMapper objectMapper;

    public WebhookService(GatewayProperties properties, WebhookVerifier verifier,
                          ApplyPspResultUseCase applyPspResult, ObjectMapper objectMapper) {
        this.properties = properties;
        this.verifier = verifier;
        this.applyPspResult = applyPspResult;
        this.objectMapper = objectMapper;
    }

    /**
     * @return true if the webhook was accepted (authentic and applied)
     */
    public boolean handle(String pspId, String rawBody, String signature) {
        GatewayProperties.Psp psp = properties.psps().stream()
                .filter(candidate -> candidate.id().equals(pspId))
                .findFirst()
                .orElse(null);
        if (psp == null) {
            log.warn("Rejecting webhook for unknown PSP '{}'", pspId);
            return false;
        }
        if (!verifier.verify(psp.webhookSecret(), rawBody, signature)) {
            log.warn("Rejecting webhook for PSP '{}': invalid signature", pspId);
            return false;
        }
        return apply(pspId, rawBody);
    }

    private boolean apply(String pspId, String rawBody) {
        try {
            JsonNode body = objectMapper.readTree(rawBody);
            PaymentIntentId paymentId = PaymentIntentId.fromString(body.path("paymentId").asText());
            String type = body.path("type").asText();
            switch (type) {
                case "payment.authorized" -> applyPspResult.authorized(paymentId,
                        new PspId(pspId), body.path("pspPaymentId").asText(),
                        body.path("authorizationCode").asText());
                case "payment.captured" -> applyPspResult.captured(paymentId, body.path("pspPaymentId").asText());
                case "payment.failed" -> applyPspResult.failed(paymentId, body.path("reason").asText("psp_failed"));
                default -> log.warn("Ignoring unknown webhook type '{}'", type);
            }
            return true;
        } catch (PaymentIntentNotFoundException e) {
            // The payment was created after the webhook was sent; the PSP should retry or it is a straggler.
            log.warn("Webhook for unknown payment ignored: {}", e.getMessage());
            return true;
        } catch (Exception e) {
            log.error("Could not apply webhook", e);
            return false;
        }
    }
}
