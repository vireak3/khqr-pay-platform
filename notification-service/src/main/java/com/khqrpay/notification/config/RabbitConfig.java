package com.khqrpay.notification.config;

import com.khqrpay.common.event.AmqpNames;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Delayed retries without a plugin, using two dead-letter hops:
 *
 * <pre>
 * payments --payment.completed / notification.retry--> notification.payment-completed
 *     | rejected (delivery failed)
 *     v  DLX notification.wait
 * notification.wait  (TTL = retry delay, no consumer)
 *     | expired
 *     v  DLX payments, routing key notification.retry  (only this queue is bound to it)
 * back to notification.payment-completed
 *
 * after max attempts the listener moves the message to notification.parking-lot
 * </pre>
 */
@Configuration
public class RabbitConfig {

    @Bean
    TopicExchange paymentsExchange() {
        return new TopicExchange(AmqpNames.PAYMENTS_EXCHANGE, true, false);
    }

    @Bean
    DirectExchange waitExchange() {
        return new DirectExchange(AmqpNames.NOTIFICATION_WAIT_EXCHANGE, true, false);
    }

    @Bean
    Queue notificationQueue() {
        return QueueBuilder.durable(AmqpNames.NOTIFICATION_QUEUE)
                .deadLetterExchange(AmqpNames.NOTIFICATION_WAIT_EXCHANGE)
                .deadLetterRoutingKey(AmqpNames.NOTIFICATION_WAIT_QUEUE)
                .build();
    }

    @Bean
    Queue waitQueue(NotificationProperties props) {
        return QueueBuilder.durable(AmqpNames.NOTIFICATION_WAIT_QUEUE)
                .ttl((int) props.retryDelay().toMillis())
                .deadLetterExchange(AmqpNames.PAYMENTS_EXCHANGE)
                .deadLetterRoutingKey(AmqpNames.NOTIFICATION_RETRY_KEY)
                .build();
    }

    @Bean
    Queue parkingLotQueue() {
        return QueueBuilder.durable(AmqpNames.NOTIFICATION_PARKING_LOT).build();
    }

    @Bean
    Binding completedBinding() {
        return BindingBuilder.bind(notificationQueue()).to(paymentsExchange()).with(AmqpNames.PAYMENT_COMPLETED_KEY);
    }

    @Bean
    Binding retryBinding() {
        return BindingBuilder.bind(notificationQueue()).to(paymentsExchange()).with(AmqpNames.NOTIFICATION_RETRY_KEY);
    }

    @Bean
    Binding waitBinding(Queue waitQueue) {
        return BindingBuilder.bind(waitQueue).to(waitExchange()).with(AmqpNames.NOTIFICATION_WAIT_QUEUE);
    }
}
