package com.khqrpay.settlement.recon;

import com.khqrpay.common.khqr.KhqrCurrency;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Pure reconciliation logic (no Spring, no database), so it is easy to test.
 * Every ledger record and statement line ends up in exactly one bucket:
 *
 * <ul>
 *   <li>MATCHED: same transaction, same amount and currency on both sides</li>
 *   <li>AMOUNT_MISMATCH: both sides have it but disagree on amount or currency</li>
 *   <li>MISSING_IN_BANK: we recorded it, the bank's statement does not have it</li>
 *   <li>MISSING_IN_LEDGER: the bank settled it, we have no record</li>
 *   <li>DUPLICATE_IN_BANK: the statement lists the same transaction more than once</li>
 * </ul>
 *
 * Only MATCHED payments are paid out to merchants, net of the merchant discount rate.
 */
public final class ReconciliationEngine {

    public enum Outcome { MATCHED, AMOUNT_MISMATCH, MISSING_IN_BANK, MISSING_IN_LEDGER, DUPLICATE_IN_BANK }

    public record Record(String transactionRef, String merchantId, BigDecimal amount, String currency) {
    }

    public record Item(String transactionRef, String merchantId, String currency,
                       BigDecimal ledgerAmount, BigDecimal bankAmount, Outcome outcome) {
    }

    public record Payout(String merchantId, String currency, int count,
                         BigDecimal gross, BigDecimal fee, BigDecimal net) {
    }

    public record Result(List<Item> items, List<Payout> payouts) {

        public long count(Outcome outcome) {
            return items.stream().filter(i -> i.outcome() == outcome).count();
        }

        public long discrepancies() {
            return items.size() - count(Outcome.MATCHED);
        }
    }

    private ReconciliationEngine() {
    }

    public static Result reconcile(Collection<Record> ledger, Collection<Record> statement, BigDecimal feeRate) {
        Map<String, Record> bank = new LinkedHashMap<>();
        List<Item> items = new ArrayList<>();
        for (Record line : statement) {
            if (bank.putIfAbsent(line.transactionRef(), line) != null) {
                items.add(new Item(line.transactionRef(), line.merchantId(), line.currency(),
                        null, line.amount(), Outcome.DUPLICATE_IN_BANK));
            }
        }

        Map<String, PayoutAccumulator> payouts = new TreeMap<>();
        Set<String> seenInLedger = new HashSet<>();
        for (Record ours : ledger) {
            if (!seenInLedger.add(ours.transactionRef())) {
                continue; // the ledger is unique by transaction ref; guard anyway
            }
            Record theirs = bank.remove(ours.transactionRef());
            Outcome outcome;
            if (theirs == null) {
                outcome = Outcome.MISSING_IN_BANK;
            } else if (!ours.currency().equalsIgnoreCase(theirs.currency())
                    || ours.amount().compareTo(theirs.amount()) != 0) {
                outcome = Outcome.AMOUNT_MISMATCH;
            } else {
                outcome = Outcome.MATCHED;
                payouts.computeIfAbsent(ours.merchantId() + "|" + ours.currency(),
                        k -> new PayoutAccumulator(ours.merchantId(), ours.currency())).add(ours.amount());
            }
            items.add(new Item(ours.transactionRef(), ours.merchantId(), ours.currency(), ours.amount(),
                    theirs == null ? null : theirs.amount(), outcome));
        }
        for (Record extra : bank.values()) {
            items.add(new Item(extra.transactionRef(), extra.merchantId(), extra.currency(), null,
                    extra.amount(), Outcome.MISSING_IN_LEDGER));
        }

        items.sort(Comparator.comparing((Item i) -> i.outcome() == Outcome.MATCHED)
                .thenComparing(Item::merchantId)
                .thenComparing(Item::transactionRef));
        List<Payout> payoutList = payouts.values().stream().map(a -> a.toPayout(feeRate)).toList();
        return new Result(List.copyOf(items), payoutList);
    }

    private static final class PayoutAccumulator {
        private final String merchantId;
        private final String currency;
        private BigDecimal gross = BigDecimal.ZERO;
        private int count;

        PayoutAccumulator(String merchantId, String currency) {
            this.merchantId = merchantId;
            this.currency = currency;
        }

        void add(BigDecimal amount) {
            gross = gross.add(amount);
            count++;
        }

        Payout toPayout(BigDecimal feeRate) {
            KhqrCurrency c = KhqrCurrency.of(currency);
            BigDecimal roundedGross = c.round(gross);
            BigDecimal fee = c.round(gross.multiply(feeRate));
            return new Payout(merchantId, currency, count, roundedGross, fee, roundedGross.subtract(fee));
        }
    }
}
