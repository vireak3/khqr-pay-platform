package com.khqrpay.payment.service;

import com.khqrpay.payment.domain.PaymentStatus;
import com.khqrpay.payment.repo.PaymentRepository;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Background jobs: expire unpaid QRs and re-publish events the broker never confirmed. */
@Component
public class PaymentMaintenanceJobs {

    private static final Logger log = LoggerFactory.getLogger(PaymentMaintenanceJobs.class);

    private final PaymentRepository payments;
    private final PaymentEventPublisher publisher;
    private final StatusCache statusCache;
    private final MeterRegistry meters;
    private final Clock clock;

    public PaymentMaintenanceJobs(PaymentRepository payments, PaymentEventPublisher publisher,
                                  StatusCache statusCache, MeterRegistry meters, Clock clock) {
        this.payments = payments;
        this.publisher = publisher;
        this.statusCache = statusCache;
        this.meters = meters;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 30_000, initialDelay = 10_000)
    public Mono<Void> expireStaleQrs() {
        return payments.findTop200ByStatusAndExpiresAtBefore(PaymentStatus.PENDING, clock.instant())
                .concatMap(p -> {
                    p.markExpired();
                    return payments.save(p)
                            .flatMap(saved -> statusCache.evict(saved.getMd5()).thenReturn(saved))
                            .doOnNext(saved -> meters.counter("khqr.payments.expired").increment())
                            // A callback paid it in the meantime: leave it alone.
                            .onErrorResume(OptimisticLockingFailureException.class, e -> Mono.empty());
                })
                .count()
                .doOnNext(n -> {
                    if (n > 0) {
                        log.info("expired {} unpaid QR(s)", n);
                    }
                })
                .onErrorResume(e -> {
                    log.warn("expiry sweep failed: {}", e.toString());
                    return Mono.empty();
                })
                .then();
    }

    @Scheduled(fixedDelay = 15_000, initialDelay = 15_000)
    public Mono<Void> relayUnpublishedEvents() {
        return payments.findTop100ByStatusAndEventPublishedFalseAndPaidAtBefore(
                        PaymentStatus.PAID, clock.instant().minus(Duration.ofSeconds(10)))
                .concatMap(publisher::publishCompleted)
                .filter(Boolean::booleanValue)
                .count()
                .doOnNext(n -> {
                    if (n > 0) {
                        log.info("outbox relay re-published {} payment event(s)", n);
                    }
                })
                .onErrorResume(e -> {
                    log.warn("outbox relay failed: {}", e.toString());
                    return Mono.empty();
                })
                .then();
    }
}
