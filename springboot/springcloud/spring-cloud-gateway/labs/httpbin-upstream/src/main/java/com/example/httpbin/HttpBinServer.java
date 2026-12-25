package com.example.httpbin;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import org.reactivestreams.Publisher;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;
import reactor.netty.http.server.HttpServerRequest;
import reactor.netty.http.server.HttpServerResponse;
import reactor.netty.http.websocket.WebsocketInbound;
import reactor.netty.http.websocket.WebsocketOutbound;
import tools.jackson.databind.json.JsonMapper;

/**
 * Tiny offline stand-in for httpbin.org: the service "behind" the gateway in both labs.
 * It echoes what it received, so you can see exactly what the gateway forwarded.
 */
public final class HttpBinServer {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private HttpBinServer() {
    }

    public static void main(String[] args) {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 5000;
        DisposableServer server = start(port);
        System.out.println("httpbin upstream listening on http://localhost:" + server.port());
        server.onDispose().block();
    }

    /** Starts on the given port; 0 picks a free one. */
    public static DisposableServer start(int port) {
        return HttpServer.create()
            .host("localhost")
            .port(port)
            .route(routes -> routes
                .ws("/echo", HttpBinServer::echo)
                .ws("/httpbin/echo", HttpBinServer::echo)
                .route(request -> true, HttpBinServer::handle))
            .bindNow();
    }

    private static Publisher<Void> echo(WebsocketInbound in, WebsocketOutbound out) {
        return out.sendString(in.receive().asString());
    }

    private static Publisher<Void> handle(HttpServerRequest request, HttpServerResponse response) {
        // Lab 2 prefixes every path with /httpbin
        String path = request.fullPath().replaceFirst("^/httpbin(?=/)", "");
        if (path.equals("/post/empty")) {
            return response.send();
        }
        Mono<String> json = request.receive().aggregate().asString().defaultIfEmpty("")
            .map(data -> describe(request, data));
        if (path.matches("/delay/\\d")) {
            json = json.delayElement(Duration.ofSeconds(path.charAt(7) - '0'));
        }
        return response.header("Content-Type", "application/json").sendString(json);
    }

    private static String describe(HttpServerRequest request, String data) {
        Map<String, String> headers = new LinkedHashMap<>();
        request.requestHeaders().forEach(header -> headers.put(header.getKey(), header.getValue()));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("method", request.method().name());
        body.put("uri", request.uri());
        body.put("headers", headers);
        body.put("data", data);
        return JSON.writeValueAsString(body);
    }

}
