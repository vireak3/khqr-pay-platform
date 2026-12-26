package com.khqrpay.settlement.web.dto;

import com.khqrpay.settlement.recon.ReconciliationEngine.Outcome;
import com.khqrpay.settlement.report.MerchantPayout;
import com.khqrpay.settlement.report.SettlementItem;
import com.khqrpay.settlement.report.SettlementReport;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record ReportView(
        LocalDate businessDate,
        Instant createdAt,
        int ledgerCount,
        int statementCount,
        int matchedCount,
        int discrepancyCount,
        long durationMs,
        List<ItemView> items,
        List<PayoutView> payouts) {

    public record ItemView(String transactionRef, String merchantId, String currency,
                           BigDecimal ledgerAmount, BigDecimal bankAmount, Outcome outcome) {

        static ItemView of(SettlementItem i) {
            return new ItemView(i.getTransactionRef(), i.getMerchantId(), i.getCurrency(),
                    i.getLedgerAmount(), i.getBankAmount(), i.getOutcome());
        }
    }

    public record PayoutView(String merchantId, String currency, int txCount,
                             BigDecimal grossAmount, BigDecimal feeAmount, BigDecimal netAmount) {

        static PayoutView of(MerchantPayout p) {
            return new PayoutView(p.getMerchantId(), p.getCurrency(), p.getTxCount(),
                    p.getGrossAmount(), p.getFeeAmount(), p.getNetAmount());
        }
    }

    public static ReportView of(SettlementReport r) {
        return new ReportView(r.getBusinessDate(), r.getCreatedAt(), r.getLedgerCount(), r.getStatementCount(),
                r.getMatchedCount(), r.getDiscrepancyCount(), r.getDurationMs(),
                r.getItems().stream().map(ItemView::of).toList(),
                r.getPayouts().stream().map(PayoutView::of).toList());
    }

    public static ReportView summary(SettlementReport r) {
        return new ReportView(r.getBusinessDate(), r.getCreatedAt(), r.getLedgerCount(), r.getStatementCount(),
                r.getMatchedCount(), r.getDiscrepancyCount(), r.getDurationMs(), List.of(), List.of());
    }
}
