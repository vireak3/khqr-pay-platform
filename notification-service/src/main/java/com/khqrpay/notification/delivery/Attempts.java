package com.khqrpay.notification.delivery;

import com.khqrpay.common.event.AmqpNames;
import java.util.List;
import java.util.Map;

/**
 * Works out which delivery attempt a message is on from RabbitMQ's x-death header: each time
 * the main queue rejects it, the broker records (queue, reason=rejected) and bumps its count.
 */
public final class Attempts {

    private Attempts() {
    }

    public static int current(List<Map<String, ?>> xDeath) {
        if (xDeath == null) {
            return 1;
        }
        long failures = 0;
        for (Map<String, ?> death : xDeath) {
            if (AmqpNames.NOTIFICATION_QUEUE.equals(String.valueOf(death.get("queue")))
                    && "rejected".equals(String.valueOf(death.get("reason")))
                    && death.get("count") instanceof Number n) {
                failures += n.longValue();
            }
        }
        return (int) failures + 1;
    }
}
