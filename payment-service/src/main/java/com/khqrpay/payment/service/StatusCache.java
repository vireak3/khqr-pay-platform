package com.khqrpay.payment.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.khqrpay.payment.domain.PaymentStatus;
import com.khqrpay.payment.web.dto.Dtos.StatusView;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Redis cache for QR status. POS terminals and banking apps poll status every second or two,
 * so a pending QR is cached briefly and a final (paid / expired) one for much longer.
 * A cache failure never fails the request: it falls back to the database.
 */
@Component
public class StatusCache {

    private static final Logger log = LoggerFactory.getLogger(StatusCache.class);
    private static final Duration PENDING_TTL = Duration.ofSeconds(2);
    private static final Duration FINAL_TTL = Duration.ofMinutes(30);

    private final ReactiveStringRedisTemplate redis;
    private final ObjectMapper mapper;

    public StatusCache(ReactiveStringRedisTemplate redis, ObjectMapper mapper) {
        this.redis = redis;
        this.mapper = mapper;
    }

    public Mono<StatusView> get(String md5) {
        return redis.opsForValue().get(key(md5))
                .flatMap(json -> Mono.fromCallable(() -> mapper.readValue(json, StatusView.class)))
                .onErrorResume(e -> {
                    log.warn("status cache read failed for {}: {}", md5, e.toString());
                    return Mono.empty();
                });
    }

    public Mono<Void> put(StatusView view) {
        Duration ttl = view.status() == PaymentStatus.PENDING ? PENDING_TTL : FINAL_TTL;
        String json;
        try {
            json = mapper.writeValueAsString(view);
        } catch (JsonProcessingException e) {
            return Mono.error(e);
        }
        return redis.opsForValue().set(key(view.md5()), json, ttl)
                .then()
                .onErrorResume(e -> {
                    log.warn("status cache write failed for {}: {}", view.md5(), e.toString());
                    return Mono.empty();
                });
    }

    public Mono<Void> evict(String md5) {
        return redis.delete(key(md5))
                .then()
                .onErrorResume(e -> {
                    log.warn("status cache evict failed for {}: {}", md5, e.toString());
                    return Mono.empty();
                });
    }

    private static String key(String md5) {
        return "payment:status:" + md5;
    }
}
