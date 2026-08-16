package com.alexkruppy.gateway.domain.payment;

public class PaymentIntentNotFoundException extends RuntimeException {

    public PaymentIntentNotFoundException(PaymentIntentId id) {
        super("Payment " + id + " not found");
    }
}
