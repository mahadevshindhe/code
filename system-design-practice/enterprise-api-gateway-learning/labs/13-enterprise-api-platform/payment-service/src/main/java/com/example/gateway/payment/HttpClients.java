package com.example.gateway.payment;

import java.time.Duration;

import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.web.client.RestClient;

@Configuration
public class HttpClients {

    private static final ClientHttpRequestInterceptor CORRELATION = (request, body, execution) -> {
        String id = MDC.get(CorrelationIdFilter.MDC_KEY);
        if (id != null) {
            request.getHeaders().set(CorrelationIdFilter.HEADER, id);
        }
        return execution.execute(request, body);
    };

    @Bean
    RestClient orderClient(RestClient.Builder builder, @Value("${lab.order-url}") String url) {
        return client(builder, url, Duration.ofSeconds(1));
    }

    @Bean
    RestClient providerClient(RestClient.Builder builder, @Value("${lab.provider-url}") String url) {
        return client(builder, url, Duration.ofSeconds(2));
    }

    private static RestClient client(RestClient.Builder builder, String url, Duration readTimeout) {
        return builder.clone().baseUrl(url).requestInterceptor(CORRELATION)
                .requestFactory(ClientHttpRequestFactoryBuilder.jdk().build(HttpClientSettings.defaults()
                        .withConnectTimeout(Duration.ofMillis(500)).withReadTimeout(readTimeout)))
                .build();
    }
}
