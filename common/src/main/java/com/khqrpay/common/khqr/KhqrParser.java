package com.khqrpay.common.khqr;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Decodes a KHQR payload into its top-level tags after checking the CRC. */
public final class KhqrParser {

    private KhqrParser() {
    }

    /** Parses and verifies a full KHQR string. Tag 63 (CRC) is included in the result. */
    public static Map<String, String> parse(String qr) {
        if (qr == null || qr.length() < 12) {
            throw new KhqrValidationException("payload is too short");
        }
        int crcStart = qr.length() - 8;
        if (!qr.startsWith("6304", crcStart)) {
            throw new KhqrValidationException("payload must end with the CRC tag 6304");
        }
        String expected = Crc16.ccittFalse(qr.substring(0, crcStart + 4));
        String actual = qr.substring(crcStart + 4);
        if (!expected.equalsIgnoreCase(actual)) {
            throw new KhqrValidationException("CRC mismatch: expected " + expected + " but was " + actual);
        }
        Map<String, String> tags = parseTlv(qr);
        if (!"01".equals(tags.get("00"))) {
            throw new KhqrValidationException("payload format indicator (tag 00) must be 01");
        }
        return tags;
    }

    /** Parses a TLV sequence (top level or the inside of a template tag such as 30, 62, 99). */
    public static Map<String, String> parseTlv(String data) {
        Map<String, String> tags = new LinkedHashMap<>();
        int i = 0;
        while (i < data.length()) {
            if (i + 4 > data.length()) {
                throw new KhqrValidationException("truncated TLV at position " + i);
            }
            String tag = data.substring(i, i + 2);
            int length;
            try {
                length = Integer.parseInt(data.substring(i + 2, i + 4));
            } catch (NumberFormatException e) {
                throw new KhqrValidationException("bad length for tag " + tag + " at position " + i);
            }
            int end = i + 4 + length;
            if (end > data.length()) {
                throw new KhqrValidationException("tag " + tag + " runs past the end of the payload");
            }
            tags.put(tag, data.substring(i + 4, end));
            i = end;
        }
        return Collections.unmodifiableMap(tags);
    }
}
