package com.alexkruppy.gateway.infrastructure.webhooks;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/**
 * Receives asynchronous PSP notifications. The raw body is read as a byte
 * array so the signature can be verified over exactly the bytes that were
 * signed.
 */
@RestController
public class WebhookController {

    private static final String SIGNATURE_HEADER = "X-Signature";

    private final WebhookService webhookService;

    public WebhookController(WebhookService webhookService) {
        this.webhookService = webhookService;
    }

    @PostMapping("/webhooks/psp/{pspId}")
    public ResponseEntity<Void> receive(@PathVariable String pspId,
                                        @RequestHeader(value = SIGNATURE_HEADER, required = false) String signature,
                                        @RequestBody byte[] rawBody) {
        if (!webhookService.handle(pspId, new String(rawBody, StandardCharsets.UTF_8), signature)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok().build();
    }
}
