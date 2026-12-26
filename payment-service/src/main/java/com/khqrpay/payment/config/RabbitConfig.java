package com.khqrpay.payment.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.khqrpay.common.event.AmqpNames;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {

    @Bean
    TopicExchange paymentsExchange() {
        return new TopicExchange(AmqpNames.PAYMENTS_EXCHANGE, true, false);
    }

    @Bean
    MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper, "com.khqrpay.*");
    }
}
