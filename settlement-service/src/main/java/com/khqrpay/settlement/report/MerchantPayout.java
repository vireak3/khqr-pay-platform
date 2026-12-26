package com.khqrpay.settlement.report;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "merchant_payout")
public class MerchantPayout {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_id")
    private SettlementReport report;

    @Column(nullable = false, length = 16)
    private String merchantId;

    @Column(nullable = false, length = 3)
    private String currency;

    private int txCount;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal grossAmount;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal feeAmount;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal netAmount;

    protected MerchantPayout() {
    }

    public MerchantPayout(String merchantId, String currency, int txCount, BigDecimal grossAmount,
                          BigDecimal feeAmount, BigDecimal netAmount) {
        this.merchantId = merchantId;
        this.currency = currency;
        this.txCount = txCount;
        this.grossAmount = grossAmount;
        this.feeAmount = feeAmount;
        this.netAmount = netAmount;
    }

    void attachTo(SettlementReport report) {
        this.report = report;
    }

    public String getMerchantId() {
        return merchantId;
    }

    public String getCurrency() {
        return currency;
    }

    public int getTxCount() {
        return txCount;
    }

    public BigDecimal getGrossAmount() {
        return grossAmount;
    }

    public BigDecimal getFeeAmount() {
        return feeAmount;
    }

    public BigDecimal getNetAmount() {
        return netAmount;
    }
}
