package com.khqrpay.settlement.report;

import com.khqrpay.settlement.recon.ReconciliationEngine.Outcome;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "settlement_item")
public class SettlementItem {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_id")
    private SettlementReport report;

    @Column(nullable = false, length = 64)
    private String transactionRef;

    @Column(nullable = false, length = 16)
    private String merchantId;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(precision = 18, scale = 2)
    private BigDecimal ledgerAmount;

    @Column(precision = 18, scale = 2)
    private BigDecimal bankAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Outcome outcome;

    protected SettlementItem() {
    }

    public SettlementItem(String transactionRef, String merchantId, String currency, BigDecimal ledgerAmount,
                          BigDecimal bankAmount, Outcome outcome) {
        this.transactionRef = transactionRef;
        this.merchantId = merchantId;
        this.currency = currency;
        this.ledgerAmount = ledgerAmount;
        this.bankAmount = bankAmount;
        this.outcome = outcome;
    }

    void attachTo(SettlementReport report) {
        this.report = report;
    }

    public String getTransactionRef() {
        return transactionRef;
    }

    public String getMerchantId() {
        return merchantId;
    }

    public String getCurrency() {
        return currency;
    }

    public BigDecimal getLedgerAmount() {
        return ledgerAmount;
    }

    public BigDecimal getBankAmount() {
        return bankAmount;
    }

    public Outcome getOutcome() {
        return outcome;
    }
}
