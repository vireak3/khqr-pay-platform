package com.khqrpay.notification.config;

import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param maxAttempts total delivery attempts before a message goes to the parking lot
 * @param retryDelay  wait between attempts (the TTL of the wait queue)
 * @param merchants   webhook endpoint and signing secret per merchant id
 */
@ConfigurationProperties("notification")
public record NotificationProperties(
        @DefaultValue("4") int maxAttempts,
        @DefaultValue("5s") Duration retryDelay,
        Map<String, Webhook> merchants) {

    public record Webhook(String url, String secret) {
    }

    public Map<String, Webhook> merchants() {
        return merchants == null ? Map.of() : merchants;
    }
}
