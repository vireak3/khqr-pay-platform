package com.khqrpay.settlement.report;

import com.khqrpay.settlement.config.SettlementProperties;
import com.khqrpay.settlement.web.ApiException;
import java.time.Clock;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Nightly run for the previous business day (Phnom Penh time). */
@Component
public class SettlementJob {

    private static final Logger log = LoggerFactory.getLogger(SettlementJob.class);

    private final SettlementService settlement;
    private final SettlementProperties props;
    private final Clock clock;

    public SettlementJob(SettlementService settlement, SettlementProperties props, Clock clock) {
        this.settlement = settlement;
        this.props = props;
        this.clock = clock;
    }

    @Scheduled(cron = "${settlement.cron:0 30 1 * * *}", zone = "${settlement.zone:Asia/Phnom_Penh}")
    public void settleYesterday() {
        LocalDate yesterday = LocalDate.now(clock.withZone(props.zone())).minusDays(1);
        try {
            settlement.run(yesterday);
        } catch (ApiException e) {
            log.warn("nightly settlement for {} skipped: {}", yesterday, e.getMessage());
        } catch (RuntimeException e) {
            log.error("nightly settlement for {} failed", yesterday, e);
        }
    }
}
