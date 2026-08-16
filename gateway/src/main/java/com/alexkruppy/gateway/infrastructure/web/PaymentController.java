package com.alexkruppy.gateway.infrastructure.web;

import com.alexkruppy.gateway.application.model.CreatePaymentCommand;
import com.alexkruppy.gateway.application.model.PaymentView;
import com.alexkruppy.gateway.application.port.in.CancelPaymentUseCase;
import com.alexkruppy.gateway.application.port.in.CapturePaymentUseCase;
import com.alexkruppy.gateway.application.port.in.CreatePaymentUseCase;
import com.alexkruppy.gateway.application.port.in.GetPaymentUseCase;
import com.alexkruppy.gateway.domain.payment.IdempotencyKey;
import com.alexkruppy.gateway.domain.payment.MerchantId;
import com.alexkruppy.gateway.domain.payment.Money;
import com.alexkruppy.gateway.domain.payment.PaymentIntentId;
import com.alexkruppy.gateway.domain.payment.PspId;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    private final CreatePaymentUseCase createPayment;
    private final CapturePaymentUseCase capturePayment;
    private final CancelPaymentUseCase cancelPayment;
    private final GetPaymentUseCase getPayment;

    public PaymentController(CreatePaymentUseCase createPayment, CapturePaymentUseCase capturePayment,
                             CancelPaymentUseCase cancelPayment, GetPaymentUseCase getPayment) {
        this.createPayment = createPayment;
        this.capturePayment = capturePayment;
        this.cancelPayment = cancelPayment;
        this.getPayment = getPayment;
    }

    @PostMapping
    public ResponseEntity<PaymentView> create(
            @RequestHeader(value = IDEMPOTENCY_KEY_HEADER) String idempotencyKey,
            @Valid @RequestBody PaymentCreateRequest request) {
        Money money = Money.of(request.amountMinor(), request.currency());
        CreatePaymentCommand command = new CreatePaymentCommand(
                new MerchantId(request.merchantId()),
                money,
                request.preferredPsp() == null ? null : new PspId(request.preferredPsp()));
        PaymentView view = createPayment.create(command, new IdempotencyKey(idempotencyKey));
        return ResponseEntity.status(HttpStatus.CREATED).body(view);
    }

    @PostMapping("/{id}/capture")
    public ResponseEntity<PaymentView> capture(@PathVariable String id,
                                               @RequestHeader(value = IDEMPOTENCY_KEY_HEADER) String idempotencyKey) {
        PaymentView view = capturePayment.capture(PaymentIntentId.fromString(id),
                new IdempotencyKey(idempotencyKey));
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(view);
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<PaymentView> cancel(@PathVariable String id,
                                              @RequestHeader(value = IDEMPOTENCY_KEY_HEADER) String idempotencyKey) {
        PaymentView view = cancelPayment.cancel(PaymentIntentId.fromString(id),
                new IdempotencyKey(idempotencyKey));
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(view);
    }

    @GetMapping("/{id}")
    public ResponseEntity<PaymentView> get(@PathVariable String id) {
        return ResponseEntity.ok(getPayment.get(PaymentIntentId.fromString(id)));
    }
}
