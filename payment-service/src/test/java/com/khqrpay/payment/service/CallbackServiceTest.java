package com.khqrpay.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.khqrpay.common.khqr.KhqrPayload;
import com.khqrpay.common.security.HmacSigner;
import com.khqrpay.payment.config.KhqrProperties;
import com.khqrpay.payment.domain.Payment;
import com.khqrpay.payment.domain.PaymentStatus;
import com.khqrpay.payment.repo.PaymentRepository;
import com.khqrpay.payment.web.ApiException;
import com.khqrpay.payment.web.dto.Dtos.BankCallback;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class CallbackServiceTest {

    private static final String SECRET = "test-secret";
    private static final Instant NOW = Instant.parse("2026-12-03T03:00:00Z");

    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private PaymentRepository repo;
    private PaymentEventPublisher publisher;
    private CallbackService service;
    private Payment payment;

    @BeforeEach
    void setUp() {
        repo = mock(PaymentRepository.class);
        StatusCache cache = mock(StatusCache.class);
        publisher = mock(PaymentEventPublisher.class);
        when(cache.evict(any())).thenReturn(Mono.empty());
        when(publisher.publishCompleted(any())).thenReturn(Mono.just(true));
        when(repo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        payment = Payment.pending(UUID.randomUUID(), "M-1001", new KhqrPayload("qr", "md5-abc"),
                new BigDecimal("2.50"), "USD", "INV-1", NOW, NOW.plus(Duration.ofMinutes(5)));
        when(repo.findByMd5("md5-abc")).thenReturn(Mono.just(payment));

        service = new CallbackService(repo, cache, publisher,
                new KhqrProperties(Duration.ofMinutes(5), "Bank", SECRET, true), mapper, new SimpleMeterRegistry());
    }

    private String body(String txRef, String amount, Instant paidAt) throws Exception {
        return mapper.writeValueAsString(new BankCallback("md5-abc", txRef, new BigDecimal(amount), "USD",
                "payer@abaa", paidAt));
    }

    @Test
    void acceptsAValidCallbackAndPublishesTheEvent() throws Exception {
        String body = body("BKG-1", "2.5", NOW.plusSeconds(30));
        StepVerifier.create(service.handle(body, HmacSigner.sign(SECRET, body)))
                .assertNext(r -> assertThat(r.result()).isEqualTo("ACCEPTED"))
                .verifyComplete();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(payment.getTransactionRef()).isEqualTo("BKG-1");
        verify(publisher).publishCompleted(payment);
    }

    @Test
    void sameTransactionTwiceIsIdempotent() throws Exception {
        String body = body("BKG-1", "2.50", NOW.plusSeconds(30));
        String sig = HmacSigner.sign(SECRET, body);
        service.handle(body, sig).block();
        StepVerifier.create(service.handle(body, sig))
                .assertNext(r -> assertThat(r.result()).isEqualTo("DUPLICATE"))
                .verifyComplete();
    }

    @Test
    void secondDifferentTransactionIsRejected() throws Exception {
        String first = body("BKG-1", "2.50", NOW.plusSeconds(30));
        service.handle(first, HmacSigner.sign(SECRET, first)).block();
        String second = body("BKG-2", "2.50", NOW.plusSeconds(40));
        StepVerifier.create(service.handle(second, HmacSigner.sign(SECRET, second)))
                .expectErrorSatisfies(e -> assertThat(((ApiException) e).code()).isEqualTo("ALREADY_PAID"))
                .verify();
    }

    @Test
    void rejectsBadSignatureWithoutTouchingTheDatabase() throws Exception {
        String body = body("BKG-1", "2.50", NOW.plusSeconds(30));
        StepVerifier.create(service.handle(body, HmacSigner.sign("wrong", body)))
                .expectErrorSatisfies(e -> assertThat(((ApiException) e).code()).isEqualTo("BAD_SIGNATURE"))
                .verify();
        verify(repo, never()).findByMd5(any());
    }

    @Test
    void rejectsAmountMismatch() throws Exception {
        String body = body("BKG-1", "2.49", NOW.plusSeconds(30));
        StepVerifier.create(service.handle(body, HmacSigner.sign(SECRET, body)))
                .expectErrorSatisfies(e -> assertThat(((ApiException) e).code()).isEqualTo("AMOUNT_MISMATCH"))
                .verify();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    void rejectsPaymentAfterExpiry() throws Exception {
        String body = body("BKG-1", "2.50", NOW.plus(Duration.ofMinutes(6)));
        StepVerifier.create(service.handle(body, HmacSigner.sign(SECRET, body)))
                .expectErrorSatisfies(e -> assertThat(((ApiException) e).code()).isEqualTo("QR_EXPIRED"))
                .verify();
    }
}
