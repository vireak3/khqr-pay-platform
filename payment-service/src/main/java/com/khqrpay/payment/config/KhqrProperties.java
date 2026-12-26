package com.khqrpay.payment.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param qrTtl          how long a dynamic QR can be paid
 * @param acquiringBank  bank name written into tag 30
 * @param callbackSecret HMAC secret the bank signs callbacks with
 * @param sandboxEnabled exposes the endpoint that simulates the bank paying a QR
 */
@ConfigurationProperties("khqr")
public record KhqrProperties(
        @DefaultValue("5m") Duration qrTtl,
        @DefaultValue("Demo Bank") String acquiringBank,
        String callbackSecret,
        @DefaultValue("false") boolean sandboxEnabled) {
}
