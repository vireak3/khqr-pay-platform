package com.khqrpay.settlement.statement;

import com.khqrpay.common.khqr.KhqrCurrency;
import com.khqrpay.settlement.ledger.LedgerEntry;
import com.khqrpay.settlement.ledger.LedgerRepository;
import com.khqrpay.settlement.web.ApiException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Loads the bank's settlement statement for a day, from CSV or (sandbox) generated. */
@Service
public class StatementService {

    private static final int PAGE_SIZE = 500;

    private final StatementRepository statements;
    private final LedgerRepository ledger;
    private final Clock clock;

    public StatementService(StatementRepository statements, LedgerRepository ledger, Clock clock) {
        this.statements = statements;
        this.ledger = ledger;
        this.clock = clock;
    }

    /**
     * Replaces the statement for {@code date} with the CSV lines
     * {@code transaction_ref,merchant_id,amount,currency} (a header row is optional).
     */
    @Transactional
    public int importCsv(LocalDate date, String csv) {
        Instant now = clock.instant();
        List<StatementLine> lines = new ArrayList<>();
        String[] rows = csv.split("\\R");
        for (int i = 0; i < rows.length; i++) {
            String row = rows[i].trim();
            if (row.isEmpty() || (i == 0 && row.toLowerCase(Locale.ROOT).startsWith("transaction_ref"))) {
                continue;
            }
            String[] cols = row.split(",");
            if (cols.length != 4) {
                throw new IllegalArgumentException("line " + (i + 1) + ": expected 4 columns but found " + cols.length);
            }
            BigDecimal amount;
            try {
                amount = new BigDecimal(cols[2].trim());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("line " + (i + 1) + ": bad amount '" + cols[2].trim() + "'");
            }
            String currency = KhqrCurrency.of(cols[3].trim()).name();
            lines.add(new StatementLine(date, cols[0].trim(), cols[1].trim(), amount, currency, "CSV", now));
        }
        statements.deleteByBusinessDate(date);
        statements.saveAll(lines);
        return lines.size();
    }

    /**
     * Demo only: builds a bank statement from our own ledger with a few realistic problems
     * injected (deterministically), so reconciliation has something to find:
     * every 4th payment (2nd, 6th, ...) settled with a different amount, every 5th (4th, 9th, ...)
     * missing from the bank file, and one bank-only transaction we never saw.
     */
    @Transactional
    public int generateSandbox(LocalDate date) {
        Instant now = clock.instant();
        List<StatementLine> lines = new ArrayList<>();
        int index = 0;
        Slice<LedgerEntry> page = ledger.findByBusinessDate(date, PageRequest.of(0, PAGE_SIZE, Sort.by("id")));
        while (true) {
            for (LedgerEntry e : page.getContent()) {
                if (index % 5 != 3) {
                    BigDecimal amount = index % 4 == 1
                            ? e.getAmount().add("KHR".equals(e.getCurrency()) ? new BigDecimal("500") : new BigDecimal("0.50"))
                            : e.getAmount();
                    lines.add(new StatementLine(date, e.getTransactionRef(), e.getMerchantId(), amount,
                            e.getCurrency(), "SANDBOX", now));
                }
                index++;
            }
            if (!page.hasNext()) {
                break;
            }
            page = ledger.findByBusinessDate(date, page.nextPageable());
        }
        if (index == 0) {
            throw ApiException.conflict("NO_LEDGER", "no payments in the ledger for " + date);
        }
        lines.add(new StatementLine(date, "BKG-UNKNOWN-" + date.toString().replace("-", ""), "M-1001",
                new BigDecimal("1.00"), "USD", "SANDBOX", now));
        statements.deleteByBusinessDate(date);
        statements.saveAll(lines);
        return lines.size();
    }
}
