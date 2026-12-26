package com.khqrpay.gateway;

import java.net.InetSocketAddress;
import java.util.Optional;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import reactor.core.publisher.Mono;

@SpringBootApplication
public class GatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }

    /** Rate-limit per merchant when the caller says who it is, otherwise per client IP. */
    @Bean
    KeyResolver merchantKeyResolver() {
        return exchange -> {
            String merchant = exchange.getRequest().getHeaders().getFirst("X-Merchant-Id");
            if (merchant != null && !merchant.isBlank()) {
                return Mono.just("merchant:" + merchant);
            }
            String ip = Optional.ofNullable(exchange.getRequest().getRemoteAddress())
                    .map(InetSocketAddress::getAddress)
                    .map(a -> a.getHostAddress())
                    .orElse("unknown");
            return Mono.just("ip:" + ip);
        };
    }
}
