package com.khqrpay.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class HmacSignerTest {

    @Test
    void matchesTheRfc4231StyleReferenceValue() {
        // HMAC-SHA256(key="key", "The quick brown fox jumps over the lazy dog")
        assertThat(HmacSigner.sign("key", "The quick brown fox jumps over the lazy dog"))
                .isEqualTo("f7bc83f430538424b13298e6aa6fb143ef4d59a14946175997479dbc2d1a3cd8");
    }

    @Test
    void verifiesOnlyTheExactBody() {
        String sig = HmacSigner.sign("secret", "{\"amount\":1}");
        assertThat(HmacSigner.verify("secret", "{\"amount\":1}", sig)).isTrue();
        assertThat(HmacSigner.verify("secret", "{\"amount\":1}", sig.toUpperCase())).isTrue();
        assertThat(HmacSigner.verify("secret", "{\"amount\":9}", sig)).isFalse();
        assertThat(HmacSigner.verify("other", "{\"amount\":1}", sig)).isFalse();
        assertThat(HmacSigner.verify("secret", "{\"amount\":1}", null)).isFalse();
    }
}
