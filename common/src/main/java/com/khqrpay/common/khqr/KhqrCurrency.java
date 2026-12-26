package com.khqrpay.common.khqr;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;

/** Currencies KHQR supports, with their ISO 4217 numeric code (tag 53) and minor units. */
public enum KhqrCurrency {
    KHR("116", 0),
    USD("840", 2);

    private final String numericCode;
    private final int decimals;

    KhqrCurrency(String numericCode, int decimals) {
        this.numericCode = numericCode;
        this.decimals = decimals;
    }

    public String numericCode() {
        return numericCode;
    }

    public int decimals() {
        return decimals;
    }

    public static KhqrCurrency of(String code) {
        if (code == null) {
            throw new KhqrValidationException("currency is required");
        }
        return Arrays.stream(values())
                .filter(c -> c.name().equalsIgnoreCase(code) || c.numericCode.equals(code))
                .findFirst()
                .orElseThrow(() -> new KhqrValidationException("unsupported currency: " + code));
    }

    /** Validates that the amount fits this currency's minor units and formats it for tag 54. */
    public String format(BigDecimal amount) {
        if (amount.signum() <= 0) {
            throw new KhqrValidationException("amount must be positive");
        }
        BigDecimal normalized = amount.stripTrailingZeros();
        if (normalized.scale() > decimals) {
            throw new KhqrValidationException(
                    "%s amounts allow at most %d decimal places".formatted(name(), decimals));
        }
        String text = amount.setScale(decimals, RoundingMode.UNNECESSARY).toPlainString();
        if (text.length() > 13) {
            throw new KhqrValidationException("amount is too large");
        }
        return text;
    }

    /** Rounds a computed amount (for example a fee) to this currency's minor units. */
    public BigDecimal round(BigDecimal amount) {
        return amount.setScale(decimals, RoundingMode.HALF_UP);
    }
}
