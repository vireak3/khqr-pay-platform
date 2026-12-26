package com.khqrpay.notification.delivery;

import static org.assertj.core.api.Assertions.assertThat;

import com.khqrpay.common.event.AmqpNames;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AttemptsTest {

    @Test
    void firstDeliveryHasNoHistory() {
        assertThat(Attempts.current(null)).isEqualTo(1);
        assertThat(Attempts.current(List.of())).isEqualTo(1);
    }

    @Test
    void countsOnlyRejectionsFromTheMainQueue() {
        List<Map<String, ?>> xDeath = List.of(
                Map.of("queue", AmqpNames.NOTIFICATION_QUEUE, "reason", "rejected", "count", 2L),
                Map.of("queue", AmqpNames.NOTIFICATION_WAIT_QUEUE, "reason", "expired", "count", 2L));
        assertThat(Attempts.current(xDeath)).isEqualTo(3);
    }
}
