package com.khqrpay.common.khqr;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.regex.Pattern;

/**
 * Builds a KHQR merchant-presented payload (EMVCo TLV layout):
 *
 * <pre>
 * 00 payload format     01 static(11)/dynamic(12)   30 merchant account (00 bakong id, 01 merchant id, 02 bank)
 * 52 MCC                53 currency                 54 amount (dynamic only)
 * 58 country KH         59 merchant name            60 merchant city
 * 62 additional data (01 bill no, 03 store, 07 terminal)
 * 99 timestamps (00 created ms, 01 expires ms)      63 CRC16
 * </pre>
 */
public final class KhqrBuilder {

    private static final Pattern BAKONG_ID = Pattern.compile("^[a-z0-9_.]{1,24}@[a-z0-9]{2,8}$");
    private static final Pattern PRINTABLE_ASCII = Pattern.compile("^[\\x20-\\x7E]*$");
    private static final String DEFAULT_MCC = "5999";

    private KhqrBuilder() {
    }

    public static KhqrPayload build(KhqrRequest r, Instant createdAt) {
        if (r.bakongAccountId() == null || !BAKONG_ID.matcher(r.bakongAccountId()).matches()) {
            throw new KhqrValidationException("bakongAccountId must look like name@bank");
        }
        requireText("merchantName", r.merchantName(), 25);
        requireText("merchantCity", r.merchantCity(), 15);
        if (r.currency() == null) {
            throw new KhqrValidationException("currency is required");
        }

        StringBuilder qr = new StringBuilder(256);
        tlv(qr, "00", "01");
        tlv(qr, "01", r.amount() != null ? "12" : "11");

        StringBuilder account = new StringBuilder();
        tlv(account, "00", r.bakongAccountId());
        optional(account, "01", "merchantId", r.merchantId(), 32);
        optional(account, "02", "acquiringBank", r.acquiringBank(), 32);
        tlv(qr, "30", account.toString());

        tlv(qr, "52", DEFAULT_MCC);
        tlv(qr, "53", r.currency().numericCode());
        if (r.amount() != null) {
            tlv(qr, "54", r.currency().format(r.amount()));
        }
        tlv(qr, "58", "KH");
        tlv(qr, "59", r.merchantName());
        tlv(qr, "60", r.merchantCity());

        StringBuilder additional = new StringBuilder();
        optional(additional, "01", "billNumber", r.billNumber(), 25);
        optional(additional, "03", "storeLabel", r.storeLabel(), 25);
        optional(additional, "07", "terminalLabel", r.terminalLabel(), 25);
        if (!additional.isEmpty()) {
            tlv(qr, "62", additional.toString());
        }

        StringBuilder timestamps = new StringBuilder();
        tlv(timestamps, "00", String.valueOf(createdAt.toEpochMilli()));
        if (r.expiresAt() != null) {
            if (!r.expiresAt().isAfter(createdAt)) {
                throw new KhqrValidationException("expiresAt must be after the creation time");
            }
            tlv(timestamps, "01", String.valueOf(r.expiresAt().toEpochMilli()));
        }
        tlv(qr, "99", timestamps.toString());

        qr.append("6304");
        qr.append(Crc16.ccittFalse(qr.toString()));
        String payload = qr.toString();
        return new KhqrPayload(payload, md5(payload));
    }

    public static String md5(String payload) {
        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            return HexFormat.of().formatHex(digest.digest(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("MD5 not available", e);
        }
    }

    private static void requireText(String field, String value, int max) {
        if (value == null || value.isBlank()) {
            throw new KhqrValidationException(field + " is required");
        }
        checkText(field, value, max);
    }

    private static void optional(StringBuilder sb, String tag, String field, String value, int max) {
        if (value != null && !value.isBlank()) {
            checkText(field, value, max);
            tlv(sb, tag, value);
        }
    }

    private static void checkText(String field, String value, int max) {
        if (value.length() > max) {
            throw new KhqrValidationException(field + " must be at most " + max + " characters");
        }
        if (!PRINTABLE_ASCII.matcher(value).matches()) {
            throw new KhqrValidationException(field + " must be printable ASCII");
        }
    }

    private static void tlv(StringBuilder sb, String tag, String value) {
        if (value.length() > 99) {
            throw new KhqrValidationException("tag " + tag + " value is longer than 99 characters");
        }
        sb.append(tag).append(String.format("%02d", value.length())).append(value);
    }
}
