package com.khqrpay.notification.delivery;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.khqrpay.common.event.AmqpNames;
import com.khqrpay.common.event.PaymentCompletedEvent;
import com.khqrpay.notification.config.NotificationProperties;
import com.khqrpay.notification.config.NotificationProperties.Webhook;
import com.khqrpay.notification.delivery.DeliveryLog.Entry;
import com.khqrpay.notification.delivery.DeliveryLog.Outcome;
import com.khqrpay.notification.delivery.WebhookClient.WebhookFailedException;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

/**
 * Tells the merchant's backend that a payment arrived. A failed delivery is rejected, which
 * sends it through the wait queue and back after the retry delay. After the last attempt the
 * message is moved to the parking lot, where an operator can replay it.
 */
@Component
public class PaymentCompletedListener {

    private static final Logger log = LoggerFactory.getLogger(PaymentCompletedListener.class);

    private final NotificationProperties props;
    private final WebhookClient webhooks;
    private final DeliveryLog deliveryLog;
    private final RabbitTemplate rabbit;
    private final ObjectMapper mapper;
    private final MeterRegistry meters;

    public PaymentCompletedListener(NotificationProperties props, WebhookClient webhooks, DeliveryLog deliveryLog,
                                    RabbitTemplate rabbit, ObjectMapper mapper, MeterRegistry meters) {
        this.props = props;
        this.webhooks = webhooks;
        this.deliveryLog = deliveryLog;
        this.rabbit = rabbit;
        this.mapper = mapper;
        this.meters = meters;
    }

    @RabbitListener(queues = AmqpNames.NOTIFICATION_QUEUE)
    public void onMessage(Message message) {
        PaymentCompletedEvent event;
        try {
            event = mapper.readValue(message.getBody(), PaymentCompletedEvent.class);
        } catch (Exception e) {
            // A message we cannot read will never succeed: park it straight away.
            log.error("unreadable message parked: {}", e.getMessage());
            rabbit.send("", AmqpNames.NOTIFICATION_PARKING_LOT, message);
            return;
        }

        int attempt = Attempts.current(message.getMessageProperties().getXDeathHeader());
        Webhook webhook = props.merchants().get(event.merchantId());
        if (webhook == null) {
            record(event, attempt, Outcome.SKIPPED, null, "no webhook configured");
            return;
        }

        String body = new String(message.getBody(), StandardCharsets.UTF_8);
        try {
            int status = webhooks.send(webhook, String.valueOf(event.eventId()), body);
            record(event, attempt, Outcome.DELIVERED, status, null);
            meters.counter("notification.webhooks", "outcome", "delivered").increment();
        } catch (WebhookFailedException e) {
            if (attempt >= props.maxAttempts()) {
                rabbit.send("", AmqpNames.NOTIFICATION_PARKING_LOT, message);
                record(event, attempt, Outcome.PARKED, e.status(), e.getMessage());
                meters.counter("notification.webhooks", "outcome", "parked").increment();
                log.warn("webhook for {} parked after {} attempts: {}", event.transactionRef(), attempt, e.getMessage());
                return;
            }
            record(event, attempt, Outcome.RETRY_SCHEDULED, e.status(), e.getMessage());
            meters.counter("notification.webhooks", "outcome", "retry").increment();
            throw new AmqpRejectAndDontRequeueException("webhook attempt " + attempt + " failed", e);
        }
    }

    private void record(PaymentCompletedEvent e, int attempt, Outcome outcome, Integer status, String detail) {
        deliveryLog.add(new Entry(Instant.now(), String.valueOf(e.eventId()), e.merchantId(), e.transactionRef(),
                e.amount(), e.currency(), attempt, outcome, status, detail));
    }
}
