package com.alexkruppy.gateway.application.model;

import com.alexkruppy.gateway.domain.payment.MerchantId;
import com.alexkruppy.gateway.domain.payment.Money;
import com.alexkruppy.gateway.domain.payment.PspId;

public record CreatePaymentCommand(MerchantId merchantId, Money money, PspId preferredPsp) {
}
