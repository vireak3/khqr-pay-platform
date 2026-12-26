package com.khqrpay.payment.web.dto;

import com.khqrpay.payment.domain.Payment;
import com.khqrpay.payment.domain.PaymentStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Request and response bodies of the payment API. */
public final class Dtos {

    private Dtos() {
    }

    public record CreateQrRequest(
            @NotBlank String merchantId,
            @NotNull @DecimalMin(value = "0.01") BigDecimal amount,
            @NotBlank @Pattern(regexp = "KHR|USD", message = "must be KHR or USD") String currency,
            @Size(max = 25) @Pattern(regexp = "[\\x20-\\x7E]*", message = "must be printable ASCII") String billNumber,
            @Size(max = 25) String terminalLabel) {
    }

    public record PaymentView(
            UUID id,
            String merchantId,
            String md5,
            String qrString,
            BigDecimal amount,
            String currency,
            String billNumber,
            PaymentStatus status,
            String transactionRef,
            String payerAccount,
            Instant createdAt,
            Instant expiresAt,
            Instant paidAt) {

        public static PaymentView of(Payment p, Instant now) {
            return new PaymentView(p.getId(), p.getMerchantId(), p.getMd5(), p.getQrString(), p.getAmount(),
                    p.getCurrency(), p.getBillNumber(), p.effectiveStatus(now), p.getTransactionRef(),
                    p.getPayerAccount(), p.getCreatedAt(), p.getExpiresAt(), p.getPaidAt());
        }
    }

    /** Small, cacheable answer to "has this QR been paid yet?". */
    public record StatusView(
            String md5,
            PaymentStatus status,
            String transactionRef,
            Instant expiresAt,
            Instant paidAt) {

        public static StatusView of(Payment p, Instant now) {
            return new StatusView(p.getMd5(), p.effectiveStatus(now), p.getTransactionRef(),
                    p.getExpiresAt(), p.getPaidAt());
        }
    }

    /** Body the bank posts to /api/payments/callback (signed with HMAC-SHA256). */
    public record BankCallback(
            String md5,
            String transactionRef,
            BigDecimal amount,
            String currency,
            String payerAccount,
            Instant paidAt) {
    }

    public record CallbackResult(String result, UUID paymentId, String transactionRef) {
    }
}
