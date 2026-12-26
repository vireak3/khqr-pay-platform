package com.khqrpay.settlement.ledger;

import com.khqrpay.common.event.PaymentCompletedEvent;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

/** Our own record of a confirmed payment, built from PaymentCompleted events. */
@Entity
@Table(name = "ledger_entry", indexes = @Index(name = "idx_ledger_business_date", columnList = "businessDate"))
public class LedgerEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String transactionRef;

    @Column(nullable = false)
    private UUID paymentId;

    @Column(nullable = false, length = 16)
    private String merchantId;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false)
    private Instant paidAt;

    @Column(nullable = false)
    private LocalDate businessDate;

    @Column(nullable = false)
    private Instant receivedAt;

    protected LedgerEntry() {
    }

    public static LedgerEntry from(PaymentCompletedEvent e, ZoneId zone, Instant receivedAt) {
        if (e.transactionRef() == null || e.merchantId() == null || e.amount() == null
                || e.currency() == null || e.paidAt() == null || e.paymentId() == null) {
            throw new IllegalArgumentException("incomplete PaymentCompleted event " + e.eventId());
        }
        LedgerEntry l = new LedgerEntry();
        l.transactionRef = e.transactionRef();
        l.paymentId = e.paymentId();
        l.merchantId = e.merchantId();
        l.amount = e.amount();
        l.currency = e.currency();
        l.paidAt = e.paidAt();
        l.businessDate = e.paidAt().atZone(zone).toLocalDate();
        l.receivedAt = receivedAt;
        return l;
    }

    public Long getId() {
        return id;
    }

    public String getTransactionRef() {
        return transactionRef;
    }

    public UUID getPaymentId() {
        return paymentId;
    }

    public String getMerchantId() {
        return merchantId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public LocalDate getBusinessDate() {
        return businessDate;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }
}
