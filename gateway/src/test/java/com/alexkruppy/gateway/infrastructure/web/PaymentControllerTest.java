package com.alexkruppy.gateway.infrastructure.web;

import com.alexkruppy.gateway.application.IdempotencyConflictException;
import com.alexkruppy.gateway.application.model.PaymentView;
import com.alexkruppy.gateway.application.port.in.CancelPaymentUseCase;
import com.alexkruppy.gateway.application.port.in.CapturePaymentUseCase;
import com.alexkruppy.gateway.application.port.in.CreatePaymentUseCase;
import com.alexkruppy.gateway.application.port.in.GetPaymentUseCase;
import com.alexkruppy.gateway.domain.payment.IdempotencyKey;
import com.alexkruppy.gateway.domain.payment.IllegalPaymentStateException;
import com.alexkruppy.gateway.domain.payment.PaymentIntentId;
import com.alexkruppy.gateway.domain.payment.PaymentIntentNotFoundException;
import com.alexkruppy.gateway.domain.payment.PaymentStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PaymentController.class)
class PaymentControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockBean
    private CreatePaymentUseCase createPayment;

    @MockBean
    private CapturePaymentUseCase capturePayment;

    @MockBean
    private CancelPaymentUseCase cancelPayment;

    @MockBean
    private GetPaymentUseCase getPayment;

    @Test
    void createReturnsCreated() throws Exception {
        when(createPayment.create(any(), any())).thenReturn(view());

        mvc.perform(post("/api/v1/payments")
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"merchantId":"merchant-1","amountMinor":25000,"currency":"EUR"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CREATED"));
    }

    @Test
    void createRequiresIdempotencyKey() throws Exception {
        mvc.perform(post("/api/v1/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"merchantId":"merchant-1","amountMinor":25000,"currency":"EUR"}"""))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createRejectsUnknownCurrency() throws Exception {
        mvc.perform(post("/api/v1/payments")
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"merchantId":"merchant-1","amountMinor":25000,"currency":"XYZ1"}"""))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createRejectsInvalidAmount() throws Exception {
        mvc.perform(post("/api/v1/payments")
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"merchantId":"merchant-1","amountMinor":-5,"currency":"EUR"}"""))
                .andExpect(status().isBadRequest());
    }

    @Test
    void captureReturnsAccepted() throws Exception {
        when(capturePayment.capture(any(), any())).thenReturn(view());

        mvc.perform(post("/api/v1/payments/{id}/capture", UUID.randomUUID())
                        .header("Idempotency-Key", "key-2"))
                .andExpect(status().isAccepted());
    }

    @Test
    void captureRejectsUnAuthorizedPayment() throws Exception {
        when(capturePayment.capture(any(), any()))
                .thenThrow(new IllegalPaymentStateException("only an AUTHORIZED payment can be captured"));

        mvc.perform(post("/api/v1/payments/{id}/capture", UUID.randomUUID())
                        .header("Idempotency-Key", "key-2"))
                .andExpect(status().isConflict());
    }

    @Test
    void createRejectsIdempotencyConflict() throws Exception {
        when(createPayment.create(any(), any()))
                .thenThrow(new IdempotencyConflictException(new IdempotencyKey("key-1")));

        mvc.perform(post("/api/v1/payments")
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"merchantId":"merchant-1","amountMinor":25000,"currency":"EUR"}"""))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void getReturnsPayment() throws Exception {
        when(getPayment.get(any())).thenReturn(view());

        mvc.perform(get("/api/v1/payments/{id}", UUID.randomUUID()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.merchantId").value("merchant-1"));
    }

    @Test
    void getReturnsNotFound() throws Exception {
        when(getPayment.get(any())).thenThrow(
                new PaymentIntentNotFoundException(PaymentIntentId.random()));

        mvc.perform(get("/api/v1/payments/{id}", UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    private static PaymentView view() {
        return new PaymentView(UUID.randomUUID(), "merchant-1", 25000, "EUR", PaymentStatus.CREATED,
                "mock-a", null, null, null, Instant.parse("2026-08-16T10:00:00Z"));
    }
}
