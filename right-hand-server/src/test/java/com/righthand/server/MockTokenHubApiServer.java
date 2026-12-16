package com.righthand.server;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

final class MockTokenHubApiServer implements AutoCloseable {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final HttpServer server;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final AtomicInteger sequence = new AtomicInteger();
    private final List<RecordedRequest> requests = Collections.synchronizedList(new ArrayList<>());
    private volatile List<Map<String, Object>> models = List.of();
    private volatile List<Map<String, Object>> endpoints = List.of();
    private volatile Failure failure;

    private MockTokenHubApiServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.setExecutor(executor);
        server.start();
    }

    static MockTokenHubApiServer start() {
        try {
            return new MockTokenHubApiServer();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    void reset() {
        requests.clear();
        models = List.of();
        endpoints = List.of();
        failure = null;
    }

    void setModels(List<Map<String, Object>> models) {
        this.models = List.copyOf(models);
    }

    void setEndpoints(List<Map<String, Object>> endpoints) {
        this.endpoints = List.copyOf(endpoints);
    }

    void failWithApiError(String errorCode, String message) {
        this.failure = new Failure(200, errorCode, message);
    }

    void failWithHttpStatus(int status) {
        this.failure = new Failure(status, null, null);
    }

    void clearFailure() {
        this.failure = null;
    }

    List<RecordedRequest> requests() {
        synchronized (requests) {
            return List.copyOf(requests);
        }
    }

    List<RecordedRequest> actions(String action) {
        synchronized (requests) {
            return requests.stream()
                    .filter(request -> action.equals(request.header("X-TC-Action")))
                    .toList();
        }
    }

    @Override
    public void close() {
        server.stop(0);
        executor.shutdownNow();
    }

    private void handle(HttpExchange exchange) throws IOException {
        byte[] body = exchange.getRequestBody().readAllBytes();
        Map<String, String> headers = new HashMap<>();
        exchange.getRequestHeaders().forEach((name, values) ->
                headers.put(name.toLowerCase(Locale.ROOT), values.getFirst()));
        RecordedRequest request = new RecordedRequest(
                exchange.getRequestMethod(),
                exchange.getRequestURI().getPath(),
                Map.copyOf(headers),
                body);
        requests.add(request);
        try {
            if (!"POST".equals(request.method()) || !"/".equals(request.path())) {
                sendJson(exchange, 404, "{\"code\":404,\"message\":\"not found\"}");
                return;
            }
            Failure currentFailure = failure;
            if (currentFailure != null) {
                if (currentFailure.httpStatus() == 200) {
                    sendApiError(exchange, currentFailure.errorCode(), currentFailure.message());
                } else {
                    sendText(exchange, currentFailure.httpStatus(), "text/plain", "mock http error");
                }
                return;
            }
            String action = request.header("X-TC-Action");
            if (action == null) {
                sendApiError(exchange, "MissingParameter.Action", "missing action");
                return;
            }
            switch (action) {
                case "DescribeModelList" -> handleModelList(exchange, request);
                case "DescribeModelEndpointList" -> handleModelEndpointList(exchange, request);
                default -> sendApiError(exchange, "UnsupportedOperation." + action, "unsupported action");
            }
        } catch (Exception exception) {
            sendQuietly(exchange, 500, "{\"code\":500,\"message\":\"mock failure\"}");
        }
    }

    private void handleModelList(HttpExchange exchange, RecordedRequest request) throws IOException {
        JsonNode body = request.json();
        Set<String> types = stringSet(body.get("ModelTypes"));
        Set<String> ids = stringSet(body.get("ModelIds"));
        List<Map<String, Object>> matched = new ArrayList<>();
        for (Map<String, Object> model : models) {
            if (types != null && !types.contains(String.valueOf(model.get("ModelType")))) {
                continue;
            }
            if (ids != null && !ids.contains(String.valueOf(model.get("ModelId")))) {
                continue;
            }
            matched.add(model);
        }
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("ModelSet", page(matched, body));
        response.put("TotalCount", matched.size());
        sendApiSuccess(exchange, response);
    }

    private void handleModelEndpointList(HttpExchange exchange, RecordedRequest request) throws IOException {
        JsonNode body = request.json();
        List<Map<String, Object>> matched = new ArrayList<>(endpoints);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("ModelEndpointSet", page(matched, body));
        response.put("TotalCount", matched.size());
        sendApiSuccess(exchange, response);
    }

    private static List<Map<String, Object>> page(List<Map<String, Object>> rows, JsonNode body) {
        long offset = number(body.get("Offset"), 0);
        long limit = number(body.get("Limit"), 20);
        int from = (int) Math.min(offset, rows.size());
        int to = (int) Math.min(from + limit, rows.size());
        return rows.subList(from, to);
    }

    private static long number(JsonNode node, long fallback) {
        if (node == null || node.isNull()) {
            return fallback;
        }
        return node.isNumber() ? node.longValue() : Long.parseLong(node.stringValue());
    }

    private static Set<String> stringSet(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        Set<String> values = new HashSet<>();
        for (JsonNode value : node) {
            values.add(value.stringValue());
        }
        return values;
    }

    private void sendApiSuccess(HttpExchange exchange, Map<String, Object> fields) throws IOException {
        Map<String, Object> response = new LinkedHashMap<>(fields);
        response.put("RequestId", "mock-tokenhub-request-" + sequence.incrementAndGet());
        sendApiResponse(exchange, response);
    }

    private void sendApiError(HttpExchange exchange, String code, String message) throws IOException {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("Code", code);
        error.put("Message", message);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("Error", error);
        response.put("RequestId", "mock-tokenhub-request-" + sequence.incrementAndGet());
        sendApiResponse(exchange, response);
    }

    private void sendApiResponse(HttpExchange exchange, Map<String, Object> response) throws IOException {
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("Response", response);
        exchange.getResponseHeaders().set("X-TC-RequestId", "mock-tokenhub-request-header-" + sequence.get());
        sendText(exchange, 200, "application/json", JSON.writeValueAsString(envelope));
    }

    private static void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        sendText(exchange, status, "application/json", body);
    }

    private static void sendText(HttpExchange exchange, int status, String contentType, String body)
            throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        if (bytes.length == 0) {
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
            return;
        }
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
        exchange.close();
    }

    private static void sendQuietly(HttpExchange exchange, int status, String body) {
        try {
            sendJson(exchange, status, body);
        } catch (IOException ignored) {
        }
    }

    record RecordedRequest(String method, String path, Map<String, String> headers, byte[] body) {
        String header(String name) {
            return headers.get(name.toLowerCase(Locale.ROOT));
        }

        JsonNode json() {
            try {
                return JSON.readTree(body);
            } catch (JacksonException exception) {
                throw new IllegalStateException(exception);
            }
        }
    }

    private record Failure(int httpStatus, String errorCode, String message) {
    }
}
