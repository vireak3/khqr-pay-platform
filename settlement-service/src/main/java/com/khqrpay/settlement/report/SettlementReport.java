package com.khqrpay.settlement.report;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Result of reconciling one business day. Re-running a day replaces its report. */
@Entity
@Table(name = "settlement_report")
public class SettlementReport {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE)
    private Long id;

    @Column(nullable = false, unique = true)
    private LocalDate businessDate;

    @Column(nullable = false)
    private Instant createdAt;

    private int ledgerCount;
    private int statementCount;
    private int matchedCount;
    private int discrepancyCount;
    private long durationMs;

    @OneToMany(mappedBy = "report", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<SettlementItem> items = new ArrayList<>();

    @OneToMany(mappedBy = "report", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<MerchantPayout> payouts = new ArrayList<>();

    protected SettlementReport() {
    }

    public SettlementReport(LocalDate businessDate, Instant createdAt, int ledgerCount, int statementCount) {
        this.businessDate = businessDate;
        this.createdAt = createdAt;
        this.ledgerCount = ledgerCount;
        this.statementCount = statementCount;
    }

    public void addItem(SettlementItem item) {
        item.attachTo(this);
        items.add(item);
    }

    public void addPayout(MerchantPayout payout) {
        payout.attachTo(this);
        payouts.add(payout);
    }

    public void setTotals(int matchedCount, int discrepancyCount, long durationMs) {
        this.matchedCount = matchedCount;
        this.discrepancyCount = discrepancyCount;
        this.durationMs = durationMs;
    }

    public Long getId() {
        return id;
    }

    public LocalDate getBusinessDate() {
        return businessDate;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public int getLedgerCount() {
        return ledgerCount;
    }

    public int getStatementCount() {
        return statementCount;
    }

    public int getMatchedCount() {
        return matchedCount;
    }

    public int getDiscrepancyCount() {
        return discrepancyCount;
    }

    public long getDurationMs() {
        return durationMs;
    }

    public List<SettlementItem> getItems() {
        return items;
    }

    public List<MerchantPayout> getPayouts() {
        return payouts;
    }
}
