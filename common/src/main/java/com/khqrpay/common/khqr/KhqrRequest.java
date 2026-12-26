package com.khqrpay.common.khqr;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Everything needed to build a merchant KHQR.
 *
 * @param bakongAccountId merchant's Bakong account, for example {@code sovann_coffee@aclb}
 * @param merchantId      acquirer-assigned merchant id (optional)
 * @param acquiringBank   name of the acquiring bank (optional)
 * @param merchantName    up to 25 ASCII characters
 * @param merchantCity    up to 15 ASCII characters
 * @param amount          null for a static QR (customer types the amount)
 * @param currency        KHR or USD
 * @param billNumber      invoice / bill reference (optional)
 * @param storeLabel      store label (optional)
 * @param terminalLabel   terminal label (optional)
 * @param expiresAt       expiry for dynamic QRs (optional)
 */
public record KhqrRequest(
        String bakongAccountId,
        String merchantId,
        String acquiringBank,
        String merchantName,
        String merchantCity,
        BigDecimal amount,
        KhqrCurrency currency,
        String billNumber,
        String storeLabel,
        String terminalLabel,
        Instant expiresAt) {
}
