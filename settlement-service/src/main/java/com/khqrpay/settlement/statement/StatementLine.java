package com.khqrpay.settlement.statement;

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

/** One line of the bank's settlement statement for a business day. */
@Entity
@Table(name = "statement_line", indexes = @Index(name = "idx_statement_business_date", columnList = "businessDate"))
public class StatementLine {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE)
    private Long id;

    @Column(nullable = false)
    private LocalDate businessDate;

    @Column(nullable = false, length = 64)
    private String transactionRef;

    @Column(nullable = false, length = 16)
    private String merchantId;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false, length = 10)
    private String source;

    @Column(nullable = false)
    private Instant importedAt;

    protected StatementLine() {
    }

    public StatementLine(LocalDate businessDate, String transactionRef, String merchantId, BigDecimal amount,
                         String currency, String source, Instant importedAt) {
        this.businessDate = businessDate;
        this.transactionRef = transactionRef;
        this.merchantId = merchantId;
        this.amount = amount;
        this.currency = currency;
        this.source = source;
        this.importedAt = importedAt;
    }

    public Long getId() {
        return id;
    }

    public LocalDate getBusinessDate() {
        return businessDate;
    }

    public String getTransactionRef() {
        return transactionRef;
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

    public String getSource() {
        return source;
    }

    public Instant getImportedAt() {
        return importedAt;
    }
}
