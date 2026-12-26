package com.khqrpay.payment.service;

import com.khqrpay.common.event.AmqpNames;
import com.khqrpay.common.event.PaymentCompletedEvent;
import com.khqrpay.payment.domain.Payment;
import com.khqrpay.payment.repo.PaymentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Publishes PaymentCompleted with publisher confirms, then flags the payment as published.
 * If the broker is down the flag stays false and {@link PaymentMaintenanceJobs} retries later
 * (a lightweight transactional outbox). Consumers de-duplicate, so a repeat is harmless.
 */
@Component
public class PaymentEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventPublisher.class);

    private final RabbitTemplate rabbit;
    private final PaymentRepository payments;

    public PaymentEventPublisher(RabbitTemplate rabbit, PaymentRepository payments) {
        this.rabbit = rabbit;
        this.payments = payments;
    }

    /** Never fails: returns true when the broker confirmed the event. */
    public Mono<Boolean> publishCompleted(Payment p) {
        PaymentCompletedEvent event = new PaymentCompletedEvent(p.getId(), p.getId(), p.getMd5(),
                p.getTransactionRef(), p.getMerchantId(), p.getAmount(), p.getCurrency(),
                p.getPayerAccount(), p.getPaidAt());

        // RabbitTemplate blocks while waiting for the confirm, so keep it off the event loop.
        return Mono.fromCallable(() -> rabbit.invoke(ops -> {
                    ops.convertAndSend(AmqpNames.PAYMENTS_EXCHANGE, AmqpNames.PAYMENT_COMPLETED_KEY, event);
                    ops.waitForConfirmsOrDie(5_000);
                    return Boolean.TRUE;
                }))
                .subscribeOn(Schedulers.boundedElastic())
                .flatMap(ok -> payments.markEventPublished(p.getId()).thenReturn(true))
                .doOnSuccess(ok -> log.info("published payment.completed for {} ({})", p.getId(), p.getTransactionRef()))
                .onErrorResume(e -> {
                    log.warn("could not publish payment.completed for {}; the outbox relay will retry: {}",
                            p.getId(), e.toString());
                    return Mono.just(false);
                });
    }
}
