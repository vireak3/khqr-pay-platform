package com.khqrpay.common.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Published by payment-service when a KHQR payment is confirmed by the bank.
 * {@code eventId} equals the payment id, so consumers can de-duplicate redeliveries.
 */
public record PaymentCompletedEvent(
        UUID eventId,
        UUID paymentId,
        String md5,
        String transactionRef,
        String merchantId,
        BigDecimal amount,
        String currency,
        String payerAccount,
        Instant paidAt) {
}
