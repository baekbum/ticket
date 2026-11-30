package dev.bum.ticket_service.config;

import feign.Retryer;
import org.springframework.context.annotation.Bean;

public class PaymentGatewayRefundFeignConfig {

    @Bean
    public Retryer refundRetryer() {

        return Retryer.NEVER_RETRY;
    }

}
