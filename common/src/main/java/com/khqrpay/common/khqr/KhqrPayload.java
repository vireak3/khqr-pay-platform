package com.khqrpay.common.khqr;

/**
 * A built KHQR string and its MD5 hash. Bakong identifies a QR by the MD5 of its payload,
 * which is why the platform uses it as the lookup key for status checks and callbacks.
 */
public record KhqrPayload(String qr, String md5) {
}
