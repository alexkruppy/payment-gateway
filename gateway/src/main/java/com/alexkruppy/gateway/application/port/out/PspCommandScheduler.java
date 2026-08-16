package com.alexkruppy.gateway.application.port.out;

import com.alexkruppy.gateway.domain.payment.Money;
import com.alexkruppy.gateway.domain.payment.PaymentIntentId;
import com.alexkruppy.gateway.domain.payment.PspId;

/**
 * Schedules PSP interactions through the transactional outbox. Because the
 * command row is written in the same transaction as the aggregate change, the
 * call to the external PSP is "at-most-once ordered" — it is retried until it
 * succeeds, but never duplicated by a crashed process.
 */
public interface PspCommandScheduler {

    void scheduleAuthorize(PaymentIntentId id, Money money, PspId preferredPsp);

    void scheduleCapture(PaymentIntentId id, Money money, PspId preferredPsp);
}
