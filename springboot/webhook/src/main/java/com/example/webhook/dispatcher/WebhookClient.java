package com.example.webhook.dispatcher;

import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;

import com.example.webhook.HmacSigner;
import com.example.webhook.WebhookProperties;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
class WebhookClient {

    private final RestClient restClient;
    private final String secret;
    private final Clock clock;

    // The auto-configured builder carries Micrometer instrumentation (http.client.requests).
    WebhookClient(RestClient.Builder builder, WebhookProperties props, Clock clock) {
        HttpClient http = HttpClient.newBuilder()
                .connectTimeout(props.outbound().connectTimeout())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(props.outbound().readTimeout());
        this.restClient = builder.requestFactory(factory).build();
        this.secret = props.outbound().secret();
        this.clock = clock;
    }

    /** Never throws for HTTP or network failures; every outcome becomes a DeliveryResult. */
    DeliveryResult send(OutboundEvent event) {
        // Fresh timestamp per attempt, so a retry hours later still passes the receiver's replay window.
        long timestamp = clock.instant().getEpochSecond();
        String eventId = event.getId().toString();
        byte[] body = event.getPayload().getBytes(StandardCharsets.UTF_8);
        long start = System.nanoTime();
        try {
            return restClient.post()
                    .uri(event.getTargetUrl())
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Event-Id", eventId)
                    .header("X-Timestamp", Long.toString(timestamp))
                    .header("X-Signature-256", HmacSigner.sign(secret, eventId, timestamp, body))
                    .body(body)
                    .exchange((request, response) -> new DeliveryResult(
                            response.getStatusCode().value(),
                            retryAfter(response.getHeaders()),
                            null,
                            Duration.ofNanos(System.nanoTime() - start)));
        } catch (RestClientException e) {
            return new DeliveryResult(null, null, e.getMessage(), Duration.ofNanos(System.nanoTime() - start));
        }
    }

    /** Only the delta-seconds form; the HTTP-date form is rare for webhook receivers. */
    private static Duration retryAfter(HttpHeaders headers) {
        String value = headers.getFirst(HttpHeaders.RETRY_AFTER);
        if (value == null) {
            return null;
        }
        try {
            return Duration.ofSeconds(Long.parseLong(value.trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
