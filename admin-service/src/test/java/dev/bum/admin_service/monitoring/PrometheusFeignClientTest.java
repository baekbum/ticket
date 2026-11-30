package dev.bum.admin_service.monitoring;

import feign.Client;
import feign.Response;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.cloud.openfeign.FeignAutoConfiguration;
import org.springframework.context.annotation.Configuration;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PrometheusFeignClientTest {

    @ParameterizedTest
    @ValueSource(strings = {"local", "prod"})
    void usesSharedTimeoutsAndPreservesPromql(String profile) {
        String promql = "sum(rate(http_requests_total{job=\"ticket-service\"}[5m])) + 1";
        Client transport = (request, options) -> {
            assertThat(options.connectTimeoutMillis()).isEqualTo(2_000);
            assertThat(options.readTimeoutMillis()).isEqualTo(30_000);

            URI uri = URI.create(request.url());
            assertThat(uri.getPath()).isEqualTo("/api/v1/query");
            assertThat(URLDecoder.decode(uri.getRawQuery(), StandardCharsets.UTF_8)).isEqualTo("query=" + promql);

            return Response.builder().request(request).status(204).headers(Map.of()).build();
        };

        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withConfiguration(AutoConfigurations.of(FeignAutoConfiguration.class, HttpMessageConvertersAutoConfiguration.class))
                .withUserConfiguration(FeignConfiguration.class)
                .withPropertyValues("spring.profiles.active=" + profile)
                .withBean(Client.class, () -> transport)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(PrometheusFeignClient.class).query(promql)).isNull();
                });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableFeignClients(clients = PrometheusFeignClient.class)
    static class FeignConfiguration {
    }
}
