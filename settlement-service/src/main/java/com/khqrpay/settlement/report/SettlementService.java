package com.khqrpay.settlement.report;

import com.khqrpay.settlement.config.SettlementProperties;
import com.khqrpay.settlement.ledger.LedgerEntry;
import com.khqrpay.settlement.ledger.LedgerRepository;
import com.khqrpay.settlement.recon.ReconciliationEngine;
import com.khqrpay.settlement.recon.ReconciliationEngine.Outcome;
import com.khqrpay.settlement.recon.ReconciliationEngine.Record;
import com.khqrpay.settlement.recon.ReconciliationEngine.Result;
import com.khqrpay.settlement.statement.StatementLine;
import com.khqrpay.settlement.statement.StatementRepository;
import com.khqrpay.settlement.web.ApiException;
import com.khqrpay.settlement.web.dto.ReportView;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The settlement batch for one business day: read the ledger in pages, read the bank's
 * statement, reconcile, and store the report with per-merchant payouts (written in JDBC
 * batches of 500).
 */
@Service
public class SettlementService {

    private static final Logger log = LoggerFactory.getLogger(SettlementService.class);
    private static final int PAGE_SIZE = 500;

    private final LedgerRepository ledger;
    private final StatementRepository statements;
    private final SettlementReportRepository reports;
    private final SettlementProperties props;
    private final MeterRegistry meters;
    private final Clock clock;

    public SettlementService(LedgerRepository ledger, StatementRepository statements,
                             SettlementReportRepository reports, SettlementProperties props,
                             MeterRegistry meters, Clock clock) {
        this.ledger = ledger;
        this.statements = statements;
        this.reports = reports;
        this.props = props;
        this.meters = meters;
        this.clock = clock;
    }

    @Transactional
    public ReportView run(LocalDate date) {
        long start = System.nanoTime();
        List<StatementLine> statementLines = statements.findByBusinessDateOrderById(date);
        if (statementLines.isEmpty()) {
            throw ApiException.conflict("NO_STATEMENT", "no bank statement imported for " + date);
        }
        List<Record> ledgerRecords = readLedger(date);
        List<Record> bankRecords = statementLines.stream()
                .map(s -> new Record(s.getTransactionRef(), s.getMerchantId(), s.getAmount(), s.getCurrency()))
                .toList();

        Result result = ReconciliationEngine.reconcile(ledgerRecords, bankRecords, props.feeRate());

        reports.findByBusinessDate(date).ifPresent(old -> {
            reports.delete(old);
            reports.flush(); // delete before insert: business_date is unique
        });

        SettlementReport report = new SettlementReport(date, clock.instant(), ledgerRecords.size(), bankRecords.size());
        result.items().forEach(i -> report.addItem(new SettlementItem(i.transactionRef(), i.merchantId(),
                i.currency(), i.ledgerAmount(), i.bankAmount(), i.outcome())));
        result.payouts().forEach(p -> report.addPayout(new MerchantPayout(p.merchantId(), p.currency(),
                p.count(), p.gross(), p.fee(), p.net())));
        long durationMs = (System.nanoTime() - start) / 1_000_000;
        report.setTotals((int) result.count(Outcome.MATCHED), (int) result.discrepancies(), durationMs);
        reports.save(report);

        meters.counter("settlement.runs").increment();
        meters.counter("settlement.discrepancies").increment(result.discrepancies());
        log.info("settlement {}: {} ledger, {} bank, {} matched, {} discrepancies in {} ms", date,
                ledgerRecords.size(), bankRecords.size(), result.count(Outcome.MATCHED),
                result.discrepancies(), durationMs);
        return ReportView.of(report);
    }

    @Transactional(readOnly = true)
    public ReportView get(LocalDate date) {
        return reports.findByBusinessDate(date)
                .map(ReportView::of)
                .orElseThrow(() -> ApiException.notFound("NO_REPORT", "no settlement report for " + date));
    }

    @Transactional(readOnly = true)
    public List<ReportView> recent() {
        return reports.findTop30ByOrderByBusinessDateDesc().stream().map(ReportView::summary).toList();
    }

    private List<Record> readLedger(LocalDate date) {
        List<Record> records = new ArrayList<>();
        Slice<LedgerEntry> page = ledger.findByBusinessDate(date, PageRequest.of(0, PAGE_SIZE, Sort.by("id")));
        while (true) {
            page.forEach(e -> records.add(new Record(e.getTransactionRef(), e.getMerchantId(), e.getAmount(),
                    e.getCurrency())));
            if (!page.hasNext()) {
                return records;
            }
            page = ledger.findByBusinessDate(date, page.nextPageable());
        }
    }
}
