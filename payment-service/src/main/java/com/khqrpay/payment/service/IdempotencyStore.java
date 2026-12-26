package com.khqrpay.payment.service;

import java.time.Duration;
import java.util.UUID;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Idempotency-Key support for QR creation. The first request with a key reserves it (SET NX)
 * with the payment id it is about to create; retries with the same key get that id back.
 */
@Component
public class IdempotencyStore {

    private static final Duration TTL = Duration.ofHours(24);

    private final ReactiveStringRedisTemplate redis;

    public IdempotencyStore(ReactiveStringRedisTemplate redis) {
        this.redis = redis;
    }

    /** Returns {@code candidate} if the key was free, otherwise the id stored by the first request. */
    public Mono<UUID> reserve(String merchantId, String key, UUID candidate) {
        String redisKey = redisKey(merchantId, key);
        return redis.opsForValue().setIfAbsent(redisKey, candidate.toString(), TTL)
                .flatMap(reserved -> reserved
                        ? Mono.just(candidate)
                        : redis.opsForValue().get(redisKey).map(UUID::fromString));
    }

    public Mono<Void> release(String merchantId, String key) {
        return redis.delete(redisKey(merchantId, key)).then();
    }

    private static String redisKey(String merchantId, String key) {
        return "idem:qr:" + merchantId + ":" + key;
    }
}
