package com.example.gateway.gateway;

import java.util.List;

import org.springframework.http.server.reactive.HttpHandler;
import org.springframework.http.server.reactive.HttpHandlerDecoratorFactory;
import org.springframework.stereotype.Component;

/**
 * The gateway is the trust boundary: external callers must not choose our trace IDs or force sampling.
 * A WebFilter would be too late, because the server span is created before the first filter runs.
 */
@Component
public class ExternalTraceContextRemover implements HttpHandlerDecoratorFactory {

    private static final List<String> TRACE_HEADERS = List.of("traceparent", "tracestate", "baggage",
            "b3", "X-B3-TraceId", "X-B3-SpanId", "X-B3-ParentSpanId", "X-B3-Sampled", "X-B3-Flags");

    @Override
    public HttpHandler apply(HttpHandler next) {
        return (request, response) -> next.handle(
                request.mutate().headers(headers -> TRACE_HEADERS.forEach(headers::remove)).build(), response);
    }
}
