package com.khqrpay.settlement.config;

import java.math.BigDecimal;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param zone           time zone that defines a business day
 * @param feeRate        merchant discount rate taken from each matched payment
 * @param sandboxEnabled exposes the endpoint that generates a demo bank statement
 */
@ConfigurationProperties("settlement")
public record SettlementProperties(
        @DefaultValue("Asia/Phnom_Penh") ZoneId zone,
        @DefaultValue("0.004") BigDecimal feeRate,
        @DefaultValue("false") boolean sandboxEnabled) {
}
