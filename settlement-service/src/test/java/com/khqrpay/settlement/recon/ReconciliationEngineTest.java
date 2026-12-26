package com.khqrpay.settlement.recon;

import static org.assertj.core.api.Assertions.assertThat;

import com.khqrpay.settlement.recon.ReconciliationEngine.Outcome;
import com.khqrpay.settlement.recon.ReconciliationEngine.Payout;
import com.khqrpay.settlement.recon.ReconciliationEngine.Record;
import com.khqrpay.settlement.recon.ReconciliationEngine.Result;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReconciliationEngineTest {

    private static final BigDecimal FEE = new BigDecimal("0.004");

    private static Record r(String ref, String merchant, String amount, String currency) {
        return new Record(ref, merchant, new BigDecimal(amount), currency);
    }

    @Test
    void sortsEveryTransactionIntoExactlyOneBucket() {
        List<Record> ledger = List.of(
                r("T1", "M-1", "10.00", "USD"),
                r("T2", "M-1", "5.00", "USD"),
                r("T3", "M-2", "40000", "KHR"),
                r("T4", "M-2", "1.00", "USD"));
        List<Record> bank = List.of(
                r("T1", "M-1", "10", "USD"),          // matched (scale differs, value equal)
                r("T2", "M-1", "4.50", "USD"),        // amount mismatch
                r("T3", "M-2", "40000", "KHR"),       // matched
                r("T9", "M-1", "7.00", "USD"),        // missing in ledger
                r("T9", "M-1", "7.00", "USD"));       // duplicate in bank
        // T4 missing in bank

        Result result = ReconciliationEngine.reconcile(ledger, bank, FEE);

        assertThat(result.count(Outcome.MATCHED)).isEqualTo(2);
        assertThat(result.count(Outcome.AMOUNT_MISMATCH)).isEqualTo(1);
        assertThat(result.count(Outcome.MISSING_IN_BANK)).isEqualTo(1);
        assertThat(result.count(Outcome.MISSING_IN_LEDGER)).isEqualTo(1);
        assertThat(result.count(Outcome.DUPLICATE_IN_BANK)).isEqualTo(1);
        assertThat(result.discrepancies()).isEqualTo(4);
        assertThat(result.items().get(0).outcome()).isNotEqualTo(Outcome.MATCHED);
    }

    @Test
    void paysOutOnlyMatchedPaymentsNetOfFeesRoundedPerCurrency() {
        List<Record> ledger = List.of(
                r("T1", "M-1", "10.00", "USD"),
                r("T2", "M-1", "2.55", "USD"),
                r("T3", "M-1", "25000", "KHR"),
                r("T4", "M-1", "99.00", "USD"));
        List<Record> bank = List.of(
                r("T1", "M-1", "10.00", "USD"),
                r("T2", "M-1", "2.55", "USD"),
                r("T3", "M-1", "25000", "KHR"));

        Result result = ReconciliationEngine.reconcile(ledger, bank, FEE);

        Payout khr = result.payouts().stream().filter(p -> p.currency().equals("KHR")).findFirst().orElseThrow();
        assertThat(khr.gross()).isEqualByComparingTo("25000");
        assertThat(khr.fee()).isEqualByComparingTo("100");
        assertThat(khr.net()).isEqualByComparingTo("24900");
        assertThat(khr.fee().scale()).isZero();

        Payout usd = result.payouts().stream().filter(p -> p.currency().equals("USD")).findFirst().orElseThrow();
        assertThat(usd.count()).isEqualTo(2);
        assertThat(usd.gross()).isEqualByComparingTo("12.55");
        assertThat(usd.fee()).isEqualByComparingTo("0.05"); // 0.0502 rounded
        assertThat(usd.net()).isEqualByComparingTo("12.50");
    }

    @Test
    void emptyInputsGiveAnEmptyReport() {
        Result result = ReconciliationEngine.reconcile(List.of(), List.of(), FEE);
        assertThat(result.items()).isEmpty();
        assertThat(result.payouts()).isEmpty();
    }
}
