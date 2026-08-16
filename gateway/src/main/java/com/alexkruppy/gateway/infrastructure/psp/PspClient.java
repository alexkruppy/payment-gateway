package com.alexkruppy.gateway.infrastructure.psp;

import com.alexkruppy.gateway.application.port.out.PspUnavailableException;
import com.alexkruppy.gateway.domain.payment.Money;
import com.alexkruppy.gateway.domain.payment.PaymentIntentId;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;

/**
 * Thin HTTP client for a single PSP. Converts transport failures and 5xx
 * responses into {@link PspUnavailableException} so the caller can fail over.
 */
public final class PspClient {

    private final RestClient restClient;
    private final String baseUrl;

    public PspClient(String baseUrl, Duration timeout) {
        this.baseUrl = baseUrl;
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(timeout);
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }

    public PspHttpResult authorize(PaymentIntentId paymentId, Money money, String mockBehavior) {
        Map<String, Object> body = Map.of(
                "paymentId", paymentId.value().toString(),
                "amountMinor", money.minorUnits(),
                "currency", money.currency().getCurrencyCode());
        try {
            ResponseEntity<JsonNode> response = restClient.post()
                    .uri("/v1/authorize")
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> {
                        if (mockBehavior != null) {
                            headers.set("X-Mock-Behavior", mockBehavior);
                        }
                    })
                    .body(body)
                    .retrieve()
                    .toEntity(JsonNode.class);
            return parse(response);
        } catch (RestClientException e) {
            throw new PspUnavailableException("Authorize request to " + baseUrl + " failed", e);
        }
    }

    public PspHttpResult capture(PaymentIntentId paymentId, Money money, String mockBehavior) {
        Map<String, Object> body = Map.of(
                "paymentId", paymentId.value().toString(),
                "amountMinor", money.minorUnits(),
                "currency", money.currency().getCurrencyCode());
        try {
            ResponseEntity<JsonNode> response = restClient.post()
                    .uri("/v1/capture")
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> {
                        if (mockBehavior != null) {
                            headers.set("X-Mock-Behavior", mockBehavior);
                        }
                    })
                    .body(body)
                    .retrieve()
                    .toEntity(JsonNode.class);
            return parse(response);
        } catch (RestClientException e) {
            throw new PspUnavailableException("Capture request to " + baseUrl + " failed", e);
        }
    }

    private static PspHttpResult parse(ResponseEntity<JsonNode> response) {
        JsonNode body = response.getBody();
        String pspPaymentId = body == null ? null : body.path("pspPaymentId").asText(null);
        String status = body == null ? null : body.path("status").asText(null);
        String authorizationCode = body == null ? null : body.path("authorizationCode").asText(null);
        String declineReason = body == null ? null : body.path("declineReason").asText(null);
        return new PspHttpResult(response.getStatusCode().value(), pspPaymentId, status, authorizationCode,
                declineReason);
    }

    public record PspHttpResult(int httpStatus, String pspPaymentId, String status, String authorizationCode,
                                String declineReason) {
    }
}
