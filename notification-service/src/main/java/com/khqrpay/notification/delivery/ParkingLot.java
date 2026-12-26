package com.khqrpay.notification.delivery;

import com.khqrpay.common.event.AmqpNames;
import java.util.Properties;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

/** Inspect and replay webhooks that ran out of attempts. */
@Component
public class ParkingLot {

    private static final int MAX_REPLAY = 1_000;

    private final RabbitTemplate rabbit;
    private final AmqpAdmin admin;

    public ParkingLot(RabbitTemplate rabbit, AmqpAdmin admin) {
        this.rabbit = rabbit;
        this.admin = admin;
    }

    public int size() {
        Properties info = admin.getQueueProperties(AmqpNames.NOTIFICATION_PARKING_LOT);
        Object count = info == null ? null : info.get(RabbitAdminKeys.MESSAGE_COUNT);
        return count instanceof Number n ? n.intValue() : 0;
    }

    /** Sends every parked message back for a fresh set of attempts. */
    public int replayAll() {
        int replayed = 0;
        Message parked;
        while (replayed < MAX_REPLAY && (parked = rabbit.receive(AmqpNames.NOTIFICATION_PARKING_LOT)) != null) {
            MessageProperties original = parked.getMessageProperties();
            // A fresh message (no x-death history), so the attempt counter starts again at 1.
            Message fresh = MessageBuilder.withBody(parked.getBody())
                    .setContentType(original.getContentType())
                    .setContentEncoding(original.getContentEncoding())
                    .setMessageId(original.getMessageId())
                    .build();
            rabbit.send(AmqpNames.PAYMENTS_EXCHANGE, AmqpNames.NOTIFICATION_RETRY_KEY, fresh);
            replayed++;
        }
        return replayed;
    }

    /** Keys of the Properties returned by {@link AmqpAdmin#getQueueProperties}. */
    private static final class RabbitAdminKeys {
        static final String MESSAGE_COUNT = "QUEUE_MESSAGE_COUNT";
    }
}
