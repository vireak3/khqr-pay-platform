package com.khqrpay.payment.web;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.khqrpay.common.security.HmacSigner;
import com.khqrpay.payment.config.KhqrProperties;
import com.khqrpay.payment.repo.PaymentRepository;
import com.khqrpay.payment.service.CallbackService;
import com.khqrpay.payment.web.dto.Dtos.BankCallback;
import com.khqrpay.payment.web.dto.Dtos.CallbackResult;
import java.time.Clock;
import java.util.Locale;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Plays the bank's side in demos: "a customer scanned this QR and paid". It builds the same
 * signed callback a real bank would send and pushes it through the normal callback path.
 * Only present when {@code khqr.sandbox-enabled=true}.
 */
@RestController
@ConditionalOnProperty(name = "khqr.sandbox-enabled", havingValue = "true")
public class SandboxController {

    private final PaymentRepository payments;
    private final CallbackService callbacks;
    private final KhqrProperties props;
    private final ObjectMapper mapper;
    private final Clock clock;

    public SandboxController(PaymentRepository payments, CallbackService callbacks, KhqrProperties props,
                             ObjectMapper mapper, Clock clock) {
        this.payments = payments;
        this.callbacks = callbacks;
        this.props = props;
        this.mapper = mapper;
        this.clock = clock;
    }

    @PostMapping("/api/sandbox/pay/{md5}")
    public Mono<CallbackResult> pay(@PathVariable String md5) {
        return payments.findByMd5(md5)
                .switchIfEmpty(Mono.error(ApiException.notFound("PAYMENT_NOT_FOUND", "unknown QR " + md5)))
                .flatMap(p -> {
                    String txRef = "BKG-" + UUID.randomUUID().toString().replace("-", "")
                            .substring(0, 12).toUpperCase(Locale.ROOT);
                    BankCallback cb = new BankCallback(p.getMd5(), txRef, p.getAmount(), p.getCurrency(),
                            "demo_payer@abaa", clock.instant());
                    String body;
                    try {
                        body = mapper.writeValueAsString(cb);
                    } catch (JsonProcessingException e) {
                        return Mono.error(e);
                    }
                    return callbacks.handle(body, HmacSigner.sign(props.callbackSecret(), body));
                });
    }
}
