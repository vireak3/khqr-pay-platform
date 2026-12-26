package com.khqrpay.payment.web;

import com.khqrpay.payment.domain.Merchant;
import com.khqrpay.payment.domain.PaymentStatus;
import com.khqrpay.payment.repo.MerchantRepository;
import com.khqrpay.payment.service.CallbackService;
import com.khqrpay.payment.service.PaymentService;
import com.khqrpay.payment.web.dto.Dtos.CallbackResult;
import com.khqrpay.payment.web.dto.Dtos.CreateQrRequest;
import com.khqrpay.payment.web.dto.Dtos.PaymentView;
import com.khqrpay.payment.web.dto.Dtos.StatusView;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@RestController
public class PaymentController {

    private final PaymentService payments;
    private final CallbackService callbacks;
    private final MerchantRepository merchants;

    public PaymentController(PaymentService payments, CallbackService callbacks, MerchantRepository merchants) {
        this.payments = payments;
        this.callbacks = callbacks;
        this.merchants = merchants;
    }

    @GetMapping("/api/merchants")
    public Flux<Merchant> merchants() {
        return merchants.findAll();
    }

    @PostMapping("/api/payments/qr")
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<PaymentView> createQr(@Valid @RequestBody CreateQrRequest request,
                                      @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey) {
        return payments.createQr(request, idempotencyKey);
    }

    @GetMapping("/api/payments")
    public Flux<PaymentView> list(@RequestParam(required = false) String merchantId,
                                  @RequestParam(required = false) PaymentStatus status) {
        return payments.list(merchantId, status);
    }

    @GetMapping("/api/payments/{id}")
    public Mono<PaymentView> get(@PathVariable UUID id) {
        return payments.get(id);
    }

    @GetMapping("/api/payments/qr/{md5}/status")
    public Mono<StatusView> status(@PathVariable String md5) {
        return payments.status(md5);
    }

    /** Called by the bank (Bakong) when a customer pays a QR. Body is signed with HMAC-SHA256. */
    @PostMapping("/api/payments/callback")
    public Mono<CallbackResult> callback(@RequestBody String rawBody,
                                         @RequestHeader(name = "X-Bakong-Signature", required = false) String signature) {
        return callbacks.handle(rawBody, signature);
    }
}
