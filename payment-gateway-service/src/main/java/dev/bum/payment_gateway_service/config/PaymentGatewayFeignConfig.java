package dev.bum.payment_gateway_service.config;

import dev.bum.payment_gateway_service.feign.FinancialSimulationFeignClient;
import dev.bum.payment_gateway_service.feign.MerchantNotificationFeignClient;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableFeignClients(clients = {FinancialSimulationFeignClient.class, MerchantNotificationFeignClient.class})
public class PaymentGatewayFeignConfig {
}
