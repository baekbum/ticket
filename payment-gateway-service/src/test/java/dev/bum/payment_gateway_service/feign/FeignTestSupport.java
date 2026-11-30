package dev.bum.payment_gateway_service.feign;

import feign.Client;
import feign.Feign;
import feign.Request;
import feign.Response;
import feign.Retryer;
import org.springframework.beans.factory.ObjectFactory;
import org.springframework.boot.autoconfigure.http.HttpMessageConverters;
import org.springframework.cloud.openfeign.support.ResponseEntityDecoder;
import org.springframework.cloud.openfeign.support.SpringDecoder;
import org.springframework.cloud.openfeign.support.SpringEncoder;
import org.springframework.cloud.openfeign.support.SpringMvcContract;
import org.springframework.http.HttpMethod;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public final class FeignTestSupport {

    private FeignTestSupport() {
    }

    public static <T> T client(Class<T> contract, Client transport) {

        ObjectFactory<HttpMessageConverters> converters = () -> new HttpMessageConverters(
                new MappingJackson2HttpMessageConverter(Jackson2ObjectMapperBuilder.json().build()));

        return Feign.builder()
                .client(transport)
                .contract(new SpringMvcContract())
                .encoder(new SpringEncoder(converters))
                .decoder(new ResponseEntityDecoder(new SpringDecoder(converters)))
                .options(new Request.Options(2, TimeUnit.SECONDS, 30, TimeUnit.SECONDS, false))
                .retryer(Retryer.NEVER_RETRY)
                .target(contract, "http://127.0.0.1");
    }

    public static Client transport(RestClient fixture) {

        return (request, options) -> {
            try {
                RestClient.RequestBodySpec outbound = fixture.method(HttpMethod.valueOf(request.httpMethod().name()))
                        .uri(URI.create(request.url()))
                        .headers(headers -> request.headers().forEach((key, values) -> headers.put(key, new ArrayList<>(values))));

                if (request.body() != null) {
                    outbound.body(request.body());
                }

                return outbound.exchange((sent, received) -> {
                    Map<String, Collection<String>> headers = new LinkedHashMap<>(received.getHeaders());
                    return Response.builder()
                            .request(request)
                            .status(received.getStatusCode().value())
                            .headers(headers)
                            .body(received.getBody().readAllBytes())
                            .build();
                });
            } catch (RestClientException failure) {
                throw new IOException(failure);
            }
        };
    }
}
