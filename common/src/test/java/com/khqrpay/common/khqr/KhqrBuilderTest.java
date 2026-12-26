package com.khqrpay.common.khqr;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

class KhqrBuilderTest {

    private static final Instant CREATED = Instant.parse("2026-12-03T03:00:00Z");

    private static KhqrRequest request(BigDecimal amount, KhqrCurrency currency) {
        return new KhqrRequest("sovann_coffee@aclb", "M-1001", "Demo Bank",
                "Sovann Coffee Toul Kork", "Phnom Penh", amount, currency,
                "INV-0001", null, "POS-01", CREATED.plusSeconds(300));
    }

    @Test
    void crcMatchesTheCcittFalseCheckValue() {
        assertThat(Crc16.ccittFalse("123456789")).isEqualTo("29B1");
    }

    @Test
    void buildsADynamicQrThatParsesBack() {
        KhqrPayload payload = KhqrBuilder.build(request(new BigDecimal("2.5"), KhqrCurrency.USD), CREATED);

        Map<String, String> tags = KhqrParser.parse(payload.qr());
        assertThat(tags.get("00")).isEqualTo("01");
        assertThat(tags.get("01")).isEqualTo("12");
        assertThat(tags.get("53")).isEqualTo("840");
        assertThat(tags.get("54")).isEqualTo("2.50");
        assertThat(tags.get("58")).isEqualTo("KH");
        assertThat(tags.get("59")).isEqualTo("Sovann Coffee Toul Kork");

        Map<String, String> account = KhqrParser.parseTlv(tags.get("30"));
        assertThat(account).containsEntry("00", "sovann_coffee@aclb").containsEntry("01", "M-1001");

        Map<String, String> additional = KhqrParser.parseTlv(tags.get("62"));
        assertThat(additional).containsEntry("01", "INV-0001").containsEntry("07", "POS-01");

        Map<String, String> timestamps = KhqrParser.parseTlv(tags.get("99"));
        assertThat(timestamps.get("00")).isEqualTo(String.valueOf(CREATED.toEpochMilli()));

        assertThat(payload.md5()).hasSize(32).isEqualTo(KhqrBuilder.md5(payload.qr()));
    }

    @Test
    void staticQrHasNoAmount() {
        KhqrPayload payload = KhqrBuilder.build(request(null, KhqrCurrency.KHR), CREATED);
        Map<String, String> tags = KhqrParser.parse(payload.qr());
        assertThat(tags.get("01")).isEqualTo("11");
        assertThat(tags).doesNotContainKey("54");
        assertThat(tags.get("53")).isEqualTo("116");
    }

    @Test
    void rielAmountsCannotHaveDecimals() {
        assertThatThrownBy(() -> KhqrBuilder.build(request(new BigDecimal("1000.5"), KhqrCurrency.KHR), CREATED))
                .isInstanceOf(KhqrValidationException.class)
                .hasMessageContaining("decimal");
        KhqrPayload ok = KhqrBuilder.build(request(new BigDecimal("10000"), KhqrCurrency.KHR), CREATED);
        assertThat(KhqrParser.parse(ok.qr()).get("54")).isEqualTo("10000");
    }

    @Test
    void tamperedPayloadFailsTheCrcCheck() {
        String qr = KhqrBuilder.build(request(new BigDecimal("2.50"), KhqrCurrency.USD), CREATED).qr();
        String tampered = qr.replace("54042.50", "54049.50");
        assertThatThrownBy(() -> KhqrParser.parse(tampered))
                .isInstanceOf(KhqrValidationException.class)
                .hasMessageContaining("CRC");
    }

    @Test
    void rejectsBadInput() {
        assertThatThrownBy(() -> KhqrBuilder.build(new KhqrRequest("not-an-account", null, null,
                "Shop", "Phnom Penh", BigDecimal.ONE, KhqrCurrency.USD, null, null, null, null), CREATED))
                .hasMessageContaining("bakongAccountId");
        assertThatThrownBy(() -> KhqrBuilder.build(new KhqrRequest("shop@aclb", null, null,
                "A merchant name that is far too long", "Phnom Penh", BigDecimal.ONE, KhqrCurrency.USD,
                null, null, null, null), CREATED))
                .hasMessageContaining("merchantName");
        assertThatThrownBy(() -> KhqrBuilder.build(request(new BigDecimal("-1"), KhqrCurrency.USD), CREATED))
                .hasMessageContaining("positive");
    }
}
