package com.khqrpay.payment.repo;

import com.khqrpay.payment.domain.Payment;
import com.khqrpay.payment.domain.PaymentStatus;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface PaymentRepository extends ReactiveCrudRepository<Payment, UUID> {

    Mono<Payment> findByMd5(String md5);

    Flux<Payment> findTop50ByOrderByCreatedAtDesc();

    Flux<Payment> findTop50ByMerchantIdOrderByCreatedAtDesc(String merchantId);

    Flux<Payment> findTop50ByStatusOrderByCreatedAtDesc(PaymentStatus status);

    Flux<Payment> findTop50ByMerchantIdAndStatusOrderByCreatedAtDesc(String merchantId, PaymentStatus status);

    Flux<Payment> findTop200ByStatusAndExpiresAtBefore(PaymentStatus status, Instant now);

    /** Outbox relay: paid payments whose event never got a broker confirm. */
    Flux<Payment> findTop100ByStatusAndEventPublishedFalseAndPaidAtBefore(PaymentStatus status, Instant before);

    /** Plain UPDATE so it does not bump the optimistic-lock version. */
    @Modifying
    @Query("UPDATE payment SET event_published = TRUE WHERE id = :id")
    Mono<Integer> markEventPublished(UUID id);
}
