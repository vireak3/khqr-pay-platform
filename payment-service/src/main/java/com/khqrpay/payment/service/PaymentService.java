package com.khqrpay.payment.service;

import com.khqrpay.common.khqr.KhqrBuilder;
import com.khqrpay.common.khqr.KhqrCurrency;
import com.khqrpay.common.khqr.KhqrPayload;
import com.khqrpay.common.khqr.KhqrRequest;
import com.khqrpay.payment.config.KhqrProperties;
import com.khqrpay.payment.domain.Payment;
import com.khqrpay.payment.domain.PaymentStatus;
import com.khqrpay.payment.repo.MerchantRepository;
import com.khqrpay.payment.repo.PaymentRepository;
import com.khqrpay.payment.web.ApiException;
import com.khqrpay.payment.web.dto.Dtos.CreateQrRequest;
import com.khqrpay.payment.web.dto.Dtos.PaymentView;
import com.khqrpay.payment.web.dto.Dtos.StatusView;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class PaymentService {

    private final PaymentRepository payments;
    private final MerchantRepository merchants;
    private final KhqrProperties props;
    private final StatusCache statusCache;
    private final IdempotencyStore idempotency;
    private final MeterRegistry meters;
    private final Clock clock;

    public PaymentService(PaymentRepository payments, MerchantRepository merchants, KhqrProperties props,
                          StatusCache statusCache, IdempotencyStore idempotency, MeterRegistry meters, Clock clock) {
        this.payments = payments;
        this.merchants = merchants;
        this.props = props;
        this.statusCache = statusCache;
        this.idempotency = idempotency;
        this.meters = meters;
        this.clock = clock;
    }

    /**
     * Creates a dynamic KHQR. With an Idempotency-Key, a retried request (for example after a
     * POS network timeout) gets the same QR back instead of a second one.
     */
    public Mono<PaymentView> createQr(CreateQrRequest req, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return create(req, UUID.randomUUID());
        }
        UUID candidate = UUID.randomUUID();
        return idempotency.reserve(req.merchantId(), idempotencyKey, candidate)
                .flatMap(id -> id.equals(candidate)
                        ? create(req, id).onErrorResume(e ->
                                idempotency.release(req.merchantId(), idempotencyKey).then(Mono.error(e)))
                        : payments.findById(id)
                                .map(this::view)
                                .switchIfEmpty(Mono.error(ApiException.conflict("IDEMPOTENCY_IN_PROGRESS",
                                        "a request with this Idempotency-Key is still being processed; retry shortly"))));
    }

    private Mono<PaymentView> create(CreateQrRequest req, UUID id) {
        KhqrCurrency currency = KhqrCurrency.of(req.currency());
        String billNumber = req.billNumber() == null || req.billNumber().isBlank()
                ? "INV-" + id.toString().substring(0, 8).toUpperCase(Locale.ROOT)
                : req.billNumber();

        return merchants.findById(req.merchantId())
                .switchIfEmpty(Mono.error(ApiException.notFound("MERCHANT_NOT_FOUND",
                        "unknown merchant " + req.merchantId())))
                .flatMap(m -> {
                    Instant now = clock.instant();
                    Instant expiresAt = now.plus(props.qrTtl());
                    KhqrPayload qr = KhqrBuilder.build(new KhqrRequest(m.bakongAccountId(), m.id(),
                            props.acquiringBank(), m.name(), m.city(), req.amount(), currency,
                            billNumber, null, req.terminalLabel(), expiresAt), now);
                    return payments.save(Payment.pending(id, m.id(), qr,
                            currency.round(req.amount()), currency.name(), billNumber, now, expiresAt));
                })
                .doOnNext(p -> meters.counter("khqr.payments.created", "currency", p.getCurrency()).increment())
                .map(this::view);
    }

    public Mono<PaymentView> get(UUID id) {
        return payments.findById(id)
                .switchIfEmpty(Mono.error(ApiException.notFound("PAYMENT_NOT_FOUND", "unknown payment " + id)))
                .map(this::view);
    }

    public Flux<PaymentView> list(String merchantId, PaymentStatus status) {
        boolean byMerchant = merchantId != null && !merchantId.isBlank();
        Flux<Payment> result;
        if (byMerchant && status != null) {
            result = payments.findTop50ByMerchantIdAndStatusOrderByCreatedAtDesc(merchantId, status);
        } else if (byMerchant) {
            result = payments.findTop50ByMerchantIdOrderByCreatedAtDesc(merchantId);
        } else if (status != null) {
            result = payments.findTop50ByStatusOrderByCreatedAtDesc(status);
        } else {
            result = payments.findTop50ByOrderByCreatedAtDesc();
        }
        return result.map(this::view);
    }

    /** Status by QR md5, served from Redis when possible. */
    public Mono<StatusView> status(String md5) {
        return statusCache.get(md5)
                .switchIfEmpty(Mono.defer(() -> payments.findByMd5(md5)
                        .switchIfEmpty(Mono.error(ApiException.notFound("PAYMENT_NOT_FOUND", "unknown QR " + md5)))
                        .map(p -> StatusView.of(p, clock.instant()))
                        .flatMap(v -> statusCache.put(v).thenReturn(v))));
    }

    private PaymentView view(Payment p) {
        return PaymentView.of(p, clock.instant());
    }
}
