package com.alexkruppy.gateway.infrastructure.persistence.jpa;

import com.alexkruppy.gateway.domain.payment.IdempotencyKey;
import com.alexkruppy.gateway.domain.payment.MerchantId;
import com.alexkruppy.gateway.domain.payment.Money;
import com.alexkruppy.gateway.domain.payment.PaymentIntent;
import com.alexkruppy.gateway.domain.payment.PaymentIntentId;
import com.alexkruppy.gateway.domain.payment.PaymentStatus;
import com.alexkruppy.gateway.domain.payment.PspId;

import java.util.Currency;

public final class PaymentIntentMapper {

    private PaymentIntentMapper() {
    }

    public static PaymentIntent toDomain(PaymentIntentJpaEntity entity) {
        return PaymentIntent.restore(
                new PaymentIntentId(entity.getId()),
                new MerchantId(entity.getMerchantId()),
                new Money(entity.getAmountMinor(), Currency.getInstance(entity.getCurrency())),
                new IdempotencyKey(entity.getIdempotencyKey()),
                entity.getCreatedAt(),
                PaymentStatus.valueOf(entity.getStatus()),
                entity.getPspId() == null ? null : new PspId(entity.getPspId()),
                entity.getPspPaymentId(),
                entity.getAuthorizationCode(),
                entity.getFailureReason());
    }

    public static PaymentIntentJpaEntity toEntity(PaymentIntent intent) {
        PaymentIntentJpaEntity entity = new PaymentIntentJpaEntity();
        entity.setId(intent.id().value());
        entity.setMerchantId(intent.merchantId().value());
        entity.setAmountMinor(intent.money().minorUnits());
        entity.setCurrency(intent.money().currency().getCurrencyCode());
        entity.setStatus(intent.status().name());
        entity.setPspId(intent.pspId() == null ? null : intent.pspId().value());
        entity.setPspPaymentId(intent.pspPaymentId());
        entity.setAuthorizationCode(intent.authorizationCode());
        entity.setFailureReason(intent.failureReason());
        entity.setIdempotencyKey(intent.idempotencyKey().value());
        entity.setCreatedAt(intent.createdAt());
        return entity;
    }
}
