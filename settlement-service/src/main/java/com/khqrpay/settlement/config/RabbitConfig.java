package com.khqrpay.settlement.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.khqrpay.common.event.AmqpNames;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * payments (topic) --payment.completed--> settlement.payment-completed
 * A message that still fails after the listener's retries is dead-lettered to
 * settlement.dlx --> settlement.payment-completed.dlq for an operator to inspect.
 */
@Configuration
public class RabbitConfig {

    @Bean
    TopicExchange paymentsExchange() {
        return new TopicExchange(AmqpNames.PAYMENTS_EXCHANGE, true, false);
    }

    @Bean
    DirectExchange settlementDlx() {
        return new DirectExchange(AmqpNames.SETTLEMENT_DLX, true, false);
    }

    @Bean
    Queue settlementQueue() {
        return QueueBuilder.durable(AmqpNames.SETTLEMENT_QUEUE)
                .deadLetterExchange(AmqpNames.SETTLEMENT_DLX)
                .deadLetterRoutingKey(AmqpNames.SETTLEMENT_DLQ)
                .build();
    }

    @Bean
    Queue settlementDlq() {
        return QueueBuilder.durable(AmqpNames.SETTLEMENT_DLQ).build();
    }

    @Bean
    Binding settlementBinding() {
        return BindingBuilder.bind(settlementQueue()).to(paymentsExchange()).with(AmqpNames.PAYMENT_COMPLETED_KEY);
    }

    @Bean
    Binding settlementDlqBinding() {
        return BindingBuilder.bind(settlementDlq()).to(settlementDlx()).with(AmqpNames.SETTLEMENT_DLQ);
    }

    @Bean
    MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper, "com.khqrpay.*");
    }
}
