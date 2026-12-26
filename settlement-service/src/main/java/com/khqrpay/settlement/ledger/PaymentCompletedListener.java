package com.khqrpay.settlement.ledger;

import com.khqrpay.common.event.AmqpNames;
import com.khqrpay.common.event.PaymentCompletedEvent;
import com.khqrpay.settlement.config.SettlementProperties;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes each confirmed payment into the ledger exactly once. RabbitMQ delivers at least once,
 * so a transaction ref already in the ledger is acknowledged and skipped. Failures are retried
 * by the listener (3 attempts) and then dead-lettered to settlement.payment-completed.dlq.
 */
@Component
public class PaymentCompletedListener {

    private static final Logger log = LoggerFactory.getLogger(PaymentCompletedListener.class);

    private final LedgerRepository ledger;
    private final SettlementProperties props;
    private final Clock clock;

    public PaymentCompletedListener(LedgerRepository ledger, SettlementProperties props, Clock clock) {
        this.ledger = ledger;
        this.props = props;
        this.clock = clock;
    }

    @RabbitListener(queues = AmqpNames.SETTLEMENT_QUEUE)
    @Transactional
    public void onPaymentCompleted(PaymentCompletedEvent event) {
        if (ledger.existsByTransactionRef(event.transactionRef())) {
            log.info("duplicate event for {} ignored", event.transactionRef());
            return;
        }
        LedgerEntry entry = ledger.save(LedgerEntry.from(event, props.zone(), clock.instant()));
        log.info("ledger += {} {} {} for {} on {}", entry.getTransactionRef(), entry.getAmount(),
                entry.getCurrency(), entry.getMerchantId(), entry.getBusinessDate());
    }
}
