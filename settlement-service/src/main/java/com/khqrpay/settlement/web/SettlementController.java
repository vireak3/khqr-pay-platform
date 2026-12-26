package com.khqrpay.settlement.web;

import com.khqrpay.settlement.config.SettlementProperties;
import com.khqrpay.settlement.ledger.LedgerEntry;
import com.khqrpay.settlement.ledger.LedgerRepository;
import com.khqrpay.settlement.report.SettlementService;
import com.khqrpay.settlement.statement.StatementRepository;
import com.khqrpay.settlement.statement.StatementService;
import com.khqrpay.settlement.web.dto.ReportView;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/settlements")
public class SettlementController {

    private final SettlementService settlement;
    private final StatementService statementService;
    private final StatementRepository statements;
    private final LedgerRepository ledger;
    private final SettlementProperties props;

    public SettlementController(SettlementService settlement, StatementService statementService,
                                StatementRepository statements, LedgerRepository ledger, SettlementProperties props) {
        this.settlement = settlement;
        this.statementService = statementService;
        this.statements = statements;
        this.ledger = ledger;
        this.props = props;
    }

    /** Counts for a day, so a UI can tell what is ready before running. */
    @GetMapping("/days/{date}")
    public Map<String, Object> day(@PathVariable @DateTimeFormat(iso = ISO.DATE) LocalDate date) {
        return Map.of("businessDate", date,
                "ledgerCount", ledger.countByBusinessDate(date),
                "statementCount", statements.countByBusinessDate(date));
    }

    @GetMapping("/ledger")
    public List<LedgerEntry> ledger(@RequestParam @DateTimeFormat(iso = ISO.DATE) LocalDate date) {
        return ledger.findByBusinessDate(date, PageRequest.of(0, 500, Sort.by("id"))).getContent();
    }

    @PostMapping(path = "/statements/{date}", consumes = "text/csv")
    public Map<String, Object> importStatement(@PathVariable @DateTimeFormat(iso = ISO.DATE) LocalDate date,
                                               @RequestBody String csv) {
        return Map.of("businessDate", date, "imported", statementService.importCsv(date, csv));
    }

    /** Demo only: generate a bank statement from the ledger with some discrepancies. */
    @PostMapping("/sandbox/statements/{date}")
    public Map<String, Object> sandboxStatement(@PathVariable @DateTimeFormat(iso = ISO.DATE) LocalDate date) {
        if (!props.sandboxEnabled()) {
            throw ApiException.notFound("SANDBOX_DISABLED", "sandbox endpoints are disabled");
        }
        return Map.of("businessDate", date, "imported", statementService.generateSandbox(date));
    }

    @PostMapping("/reports/{date}/run")
    public ReportView run(@PathVariable @DateTimeFormat(iso = ISO.DATE) LocalDate date) {
        return settlement.run(date);
    }

    @GetMapping("/reports/{date}")
    public ReportView report(@PathVariable @DateTimeFormat(iso = ISO.DATE) LocalDate date) {
        return settlement.get(date);
    }

    @GetMapping("/reports")
    public List<ReportView> reports() {
        return settlement.recent();
    }
}
