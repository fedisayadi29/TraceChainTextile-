package com.tracechain.gateway.support;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Service amont simulé (serveur HTTP du JDK) : répond 200 aux lectures et 201 aux écritures,
 * et mémorise la dernière requête reçue pour vérifier ce que la gateway transmet.
 */
public final class UpstreamStub {

    /** Dernière requête reçue par l'amont. */
    public record Received(String method, String path, String traceparent, String requestId, String authorization) {
    }

    private final HttpServer server;
    private final AtomicReference<Received> last = new AtomicReference<>();

    public UpstreamStub() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/", this::handle);
        server.start();
    }

    private void handle(HttpExchange exchange) throws IOException {
        Received received = new Received(exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
                exchange.getRequestHeaders().getFirst("traceparent"),
                exchange.getRequestHeaders().getFirst("X-Request-Id"),
                exchange.getRequestHeaders().getFirst("Authorization"));
        last.set(received);
        exchange.getRequestBody().readAllBytes();
        byte[] body = ("{\"upstream\":\"passport-service simulé\",\"method\":\"" + received.method()
                + "\",\"path\":\"" + received.path() + "\"}").getBytes(StandardCharsets.UTF_8);
        int status = "GET".equals(received.method()) ? 200 : 201;
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    public Received last() {
        return last.get();
    }

    public void reset() {
        last.set(null);
    }
}
