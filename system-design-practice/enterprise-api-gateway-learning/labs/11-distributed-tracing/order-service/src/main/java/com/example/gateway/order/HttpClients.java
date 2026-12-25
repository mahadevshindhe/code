package com.example.gateway.order;

import io.micrometer.context.ContextRegistry;
import io.micrometer.context.integration.Slf4jThreadLocalAccessor;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.web.client.RestClient;

@Configuration
public class HttpClients {

    /** Forwards the correlation ID. The trace headers are added by the instrumentation of the builder. */
    private static final ClientHttpRequestInterceptor CORRELATION = (request, body, execution) -> {
        String id = MDC.get(CorrelationIdFilter.MDC_KEY);
        if (id != null) {
            request.getHeaders().set(CorrelationIdFilter.HEADER, id);
        }
        return execution.execute(request, body);
    };

    public HttpClients() {
        // Lets a context-aware executor carry the correlation ID to its threads, like the trace.
        ContextRegistry.getInstance().registerThreadLocalAccessor(new Slf4jThreadLocalAccessor(CorrelationIdFilter.MDC_KEY));
    }

    @Bean
    RestClient inventoryClient(RestClient.Builder builder, @Value("${lab.inventory-url}") String url) {
        return builder.clone().baseUrl(url).requestInterceptor(CORRELATION).build();
    }

    @Bean
    RestClient paymentClient(RestClient.Builder builder, @Value("${lab.payment-url}") String url,
            @Value("${lab.broken-propagation}") boolean broken) {
        // RestClient.builder() bypasses Spring Boot: no observation, therefore no traceparent header.
        RestClient.Builder source = broken ? RestClient.builder() : builder.clone();
        return source.baseUrl(url).requestInterceptor(CORRELATION).build();
    }
}
