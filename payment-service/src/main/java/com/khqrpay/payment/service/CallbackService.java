package com.khqrpay.payment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.khqrpay.common.security.HmacSigner;
import com.khqrpay.payment.config.KhqrProperties;
import com.khqrpay.payment.domain.Payment;
import com.khqrpay.payment.domain.PaymentStatus;
import com.khqrpay.payment.repo.PaymentRepository;
import com.khqrpay.payment.web.ApiException;
import com.khqrpay.payment.web.dto.Dtos.BankCallback;
import com.khqrpay.payment.web.dto.Dtos.CallbackResult;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Handles the bank's "this QR was paid" callback. Banks retry callbacks, so the handler is
 * idempotent: the same transaction twice is acknowledged, a different one is rejected.
 */
@Service
public class CallbackService {

    private static final Logger log = LoggerFactory.getLogger(CallbackService.class);

    private final PaymentRepository payments;
    private final StatusCache statusCache;
    private final PaymentEventPublisher publisher;
    private final KhqrProperties props;
    private final ObjectMapper mapper;
    private final MeterRegistry meters;

    public CallbackService(PaymentRepository payments, StatusCache statusCache, PaymentEventPublisher publisher,
                           KhqrProperties props, ObjectMapper mapper, MeterRegistry meters) {
        this.payments = payments;
        this.statusCache = statusCache;
        this.publisher = publisher;
        this.props = props;
        this.mapper = mapper;
        this.meters = meters;
    }

    /** @param rawBody the exact bytes the bank signed; the signature is checked before parsing. */
    public Mono<CallbackResult> handle(String rawBody, String signature) {
        if (!HmacSigner.verify(props.callbackSecret(), rawBody, signature)) {
            meters.counter("khqr.callbacks.rejected", "reason", "signature").increment();
            return Mono.error(ApiException.unauthorized("BAD_SIGNATURE", "callback signature is invalid"));
        }
        return Mono.fromCallable(() -> mapper.readValue(rawBody, BankCallback.class))
                .onErrorMap(e -> new IllegalArgumentException("callback body is not valid JSON"))
                .flatMap(this::validate)
                .flatMap(cb -> apply(cb)
                        // Lost a race with a concurrent callback for the same QR: re-read and decide again.
                        .onErrorResume(OptimisticLockingFailureException.class, e -> apply(cb)));
    }

    private Mono<BankCallback> validate(BankCallback cb) {
        if (cb.md5() == null || cb.transactionRef() == null || cb.amount() == null
                || cb.currency() == null || cb.paidAt() == null) {
            return Mono.error(new IllegalArgumentException(
                    "callback needs md5, transactionRef, amount, currency and paidAt"));
        }
        return Mono.just(cb);
    }

    private Mono<CallbackResult> apply(BankCallback cb) {
        return payments.findByMd5(cb.md5())
                .switchIfEmpty(Mono.error(ApiException.notFound("PAYMENT_NOT_FOUND", "unknown QR " + cb.md5())))
                .flatMap(p -> settle(p, cb));
    }

    private Mono<CallbackResult> settle(Payment p, BankCallback cb) {
        if (p.getStatus() == PaymentStatus.PAID) {
            if (cb.transactionRef().equals(p.getTransactionRef())) {
                return Mono.just(new CallbackResult("DUPLICATE", p.getId(), p.getTransactionRef()));
            }
            return Mono.error(ApiException.conflict("ALREADY_PAID",
                    "QR was already paid by transaction " + p.getTransactionRef()));
        }
        if (p.getStatus() == PaymentStatus.EXPIRED || cb.paidAt().isAfter(p.getExpiresAt())) {
            meters.counter("khqr.callbacks.rejected", "reason", "expired").increment();
            return Mono.error(ApiException.conflict("QR_EXPIRED",
                    "payment arrived after the QR expired; it must be refunded"));
        }
        if (!p.getCurrency().equalsIgnoreCase(cb.currency()) || p.getAmount().compareTo(cb.amount()) != 0) {
            meters.counter("khqr.callbacks.rejected", "reason", "amount").increment();
            return Mono.error(ApiException.unprocessable("AMOUNT_MISMATCH",
                    "expected %s %s but bank reported %s %s".formatted(
                            p.getAmount(), p.getCurrency(), cb.amount(), cb.currency())));
        }

        p.markPaid(cb.transactionRef(), cb.payerAccount(), cb.paidAt());
        return payments.save(p)
                .flatMap(saved -> statusCache.evict(saved.getMd5()).thenReturn(saved))
                .flatMap(saved -> publisher.publishCompleted(saved).thenReturn(saved))
                .doOnNext(saved -> {
                    meters.counter("khqr.payments.completed", "currency", saved.getCurrency()).increment();
                    log.info("payment {} paid: {} {} by {} ({})", saved.getId(), saved.getAmount(),
                            saved.getCurrency(), saved.getPayerAccount(), saved.getTransactionRef());
                })
                .map(saved -> new CallbackResult("ACCEPTED", saved.getId(), saved.getTransactionRef()));
    }
}
