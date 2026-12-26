package com.khqrpay.payment.domain;

import com.khqrpay.common.khqr.KhqrPayload;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

/**
 * One KHQR payment. {@code version} gives optimistic locking, so two callbacks racing for the
 * same QR cannot both mark it paid.
 */
@Table("payment")
public class Payment {

    @Id
    private UUID id;
    @Version
    private Long version;
    private String merchantId;
    private String md5;
    private String qrString;
    private BigDecimal amount;
    private String currency;
    private String billNumber;
    private PaymentStatus status;
    private String transactionRef;
    private String payerAccount;
    private Instant createdAt;
    private Instant expiresAt;
    private Instant paidAt;
    private boolean eventPublished;

    public static Payment pending(UUID id, String merchantId, KhqrPayload qr, BigDecimal amount,
                                  String currency, String billNumber, Instant createdAt, Instant expiresAt) {
        Payment p = new Payment();
        p.id = id;
        p.merchantId = merchantId;
        p.md5 = qr.md5();
        p.qrString = qr.qr();
        p.amount = amount;
        p.currency = currency;
        p.billNumber = billNumber;
        p.status = PaymentStatus.PENDING;
        p.createdAt = createdAt;
        p.expiresAt = expiresAt;
        return p;
    }

    public void markPaid(String transactionRef, String payerAccount, Instant paidAt) {
        if (status != PaymentStatus.PENDING) {
            throw new IllegalStateException("payment " + id + " is " + status);
        }
        this.status = PaymentStatus.PAID;
        this.transactionRef = transactionRef;
        this.payerAccount = payerAccount;
        this.paidAt = paidAt;
    }

    public void markExpired() {
        if (status != PaymentStatus.PENDING) {
            throw new IllegalStateException("payment " + id + " is " + status);
        }
        this.status = PaymentStatus.EXPIRED;
    }

    /** What a client should see: a pending QR past its expiry is already expired. */
    public PaymentStatus effectiveStatus(Instant now) {
        return status == PaymentStatus.PENDING && !expiresAt.isAfter(now) ? PaymentStatus.EXPIRED : status;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }

    public String getMerchantId() {
        return merchantId;
    }

    public void setMerchantId(String merchantId) {
        this.merchantId = merchantId;
    }

    public String getMd5() {
        return md5;
    }

    public void setMd5(String md5) {
        this.md5 = md5;
    }

    public String getQrString() {
        return qrString;
    }

    public void setQrString(String qrString) {
        this.qrString = qrString;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public String getBillNumber() {
        return billNumber;
    }

    public void setBillNumber(String billNumber) {
        this.billNumber = billNumber;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public void setStatus(PaymentStatus status) {
        this.status = status;
    }

    public String getTransactionRef() {
        return transactionRef;
    }

    public void setTransactionRef(String transactionRef) {
        this.transactionRef = transactionRef;
    }

    public String getPayerAccount() {
        return payerAccount;
    }

    public void setPayerAccount(String payerAccount) {
        this.payerAccount = payerAccount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public void setPaidAt(Instant paidAt) {
        this.paidAt = paidAt;
    }

    public boolean isEventPublished() {
        return eventPublished;
    }

    public void setEventPublished(boolean eventPublished) {
        this.eventPublished = eventPublished;
    }
}
