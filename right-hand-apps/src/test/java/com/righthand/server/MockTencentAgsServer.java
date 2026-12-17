package com.righthand.server;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

final class MockTencentAgsServer implements AutoCloseable {
    static final String API_KEY = "test-api-key-secret";
    static final String API_KEY_ENV = "TEST_TENCENT_AGS_API_KEY";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String COMMAND_SENTINEL = "__RIGHT_HAND_COMMAND_RESULT__";

    private final HttpServer server;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final AtomicInteger sequence = new AtomicInteger();
    private final List<RecordedRequest> requests = Collections.synchronizedList(new ArrayList<>());
    private final Map<String, SandboxState> sandboxes = new ConcurrentHashMap<>();
    private final Map<String, byte[]> files = new ConcurrentHashMap<>();

    private MockTencentAgsServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.setExecutor(executor);
        server.start();
    }

    static MockTencentAgsServer start() {
        try {
            return new MockTencentAgsServer();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    String envdTemplate() {
        return baseUrl() + "/envd/{sandboxId}/{port}";
    }

    List<RecordedRequest> requests() {
        synchronized (requests) {
            return List.copyOf(requests);
        }
    }

    List<RecordedRequest> requestsMatching(String method, String pathSubstring) {
        return requests().stream()
                .filter(request -> request.method().equals(method) && request.path().contains(pathSubstring))
                .toList();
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
                exchange.getRequestURI().getRawQuery(),
                Map.copyOf(headers),
                body);
        requests.add(request);
        try {
            if (request.path().startsWith("/envd/")) {
                handleEnvd(exchange, request);
                return;
            }
            if (request.path().equals("/v2/sandboxes")
                    || request.path().startsWith("/v2/sandboxes/")
                    || request.path().startsWith("/sandboxes/")) {
                if (!API_KEY.equals(request.header("X-API-KEY"))) {
                    sendJson(exchange, 401, "{\"code\":401,\"message\":\"invalid api key\"}");
                    return;
                }
                handleControl(exchange, request);
                return;
            }
            sendJson(exchange, 404, "{\"code\":404,\"message\":\"not found\"}");
        } catch (Exception exception) {
            sendQuietly(exchange, 500, "{\"code\":500,\"message\":\"mock failure\"}");
        }
    }

    private void handleControl(HttpExchange exchange, RecordedRequest request) throws IOException {
        String path = request.path();
        String method = request.method();
        if (path.equals("/v2/sandboxes")) {
            if ("POST".equals(method)) {
                handleCreate(exchange, request);
                return;
            }
            if ("GET".equals(method)) {
                List<Map<String, Object>> items = new ArrayList<>();
                for (SandboxState sandbox : sandboxes.values()) {
                    items.add(sandboxJson(sandbox, true));
                }
                sendJson(exchange, 200, JSON.writeValueAsString(items));
                return;
            }
        }
        if (path.startsWith("/v2/sandboxes/") && path.endsWith("/connect") && "POST".equals(method)) {
            String sandboxId = path.substring("/v2/sandboxes/".length(), path.length() - "/connect".length());
            handleConnect(exchange, sandboxId);
            return;
        }
        if (path.startsWith("/sandboxes/")) {
            String rest = path.substring("/sandboxes/".length());
            String[] parts = rest.split("/");
            String sandboxId = parts[0];
            if (parts.length == 1 && "GET".equals(method)) {
                SandboxState sandbox = sandboxes.get(sandboxId);
                if (sandbox == null) {
                    sendJson(exchange, 404, "{\"code\":404,\"message\":\"sandbox not found\"}");
                    return;
                }
                sendJson(exchange, 200, JSON.writeValueAsString(sandboxJson(sandbox, true)));
                return;
            }
            if (parts.length == 1 && "DELETE".equals(method)) {
                SandboxState removed = sandboxes.remove(sandboxId);
                if (removed == null) {
                    sendJson(exchange, 404, "{\"code\":404,\"message\":\"sandbox not found\"}");
                    return;
                }
                files.keySet().removeIf(key -> key.startsWith(sandboxId + "::"));
                sendEmpty(exchange, 204);
                return;
            }
            if (parts.length == 2 && "POST".equals(method)) {
                SandboxState sandbox = sandboxes.get(sandboxId);
                if (sandbox == null) {
                    sendJson(exchange, 404, "{\"code\":404,\"message\":\"sandbox not found\"}");
                    return;
                }
                switch (parts[1]) {
                    case "pause" -> {
                        sandbox.state = "paused";
                        sendEmpty(exchange, 204);
                    }
                    case "timeout" -> sendEmpty(exchange, 204);
                    case "resume" -> handleConnect(exchange, sandboxId);
                    default -> sendJson(exchange, 404, "{\"code\":404,\"message\":\"not found\"}");
                }
                return;
            }
        }
        sendJson(exchange, 404, "{\"code\":404,\"message\":\"not found\"}");
    }

    private void handleCreate(HttpExchange exchange, RecordedRequest request) throws IOException {
        JsonNode body = parseBody(request);
        String template = text(body, "templateID");
        if ("rejected-template".equals(template)) {
            sendJson(
                    exchange,
                    400,
                    "{\"code\":400,\"message\":\"template is not available\",\"debug\":\"RAW-RESPONSE-LEAK-MARKER\"}");
            return;
        }
        if ("missing-template".equals(template)) {
            sendJson(exchange, 404, "{\"code\":404,\"message\":\"template not found\"}");
            return;
        }
        if ("unavailable-template".equals(template)) {
            sendJson(exchange, 503, "{\"code\":503,\"message\":\"provider node overloaded\"}");
            return;
        }
        if ("redirect-template".equals(template)) {
            exchange.getResponseHeaders().set("Location", baseUrl() + "/redirect-target");
            sendText(exchange, 302, "text/plain", "");
            return;
        }
        int id = sequence.incrementAndGet();
        String sandboxId = "sbx-" + id;
        SandboxState sandbox = new SandboxState(sandboxId, template);
        sandbox.envdAccessToken = "envd-secret-" + id;
        sandbox.trafficAccessToken = "traffic-secret-" + id;
        sandboxes.put(sandboxId, sandbox);
        sendJson(exchange, 201, JSON.writeValueAsString(sandboxJson(sandbox, true)));
    }

    private void handleConnect(HttpExchange exchange, String sandboxId) throws IOException {
        SandboxState sandbox = sandboxes.get(sandboxId);
        if (sandbox == null) {
            sendJson(exchange, 404, "{\"code\":404,\"message\":\"sandbox not found\"}");
            return;
        }
        int id = sequence.incrementAndGet();
        sandbox.state = "running";
        sandbox.envdAccessToken = "envd-rotated-" + id;
        sandbox.trafficAccessToken = "traffic-rotated-" + id;
        sendJson(exchange, 201, JSON.writeValueAsString(sandboxJson(sandbox, true)));
    }

    private void handleEnvd(HttpExchange exchange, RecordedRequest request) throws IOException {
        String[] parts = request.path().split("/");
        if (parts.length != 5 || !"envd".equals(parts[1])) {
            sendJson(exchange, 404, "{\"code\":404,\"message\":\"not found\"}");
            return;
        }
        String sandboxId = parts[2];
        int port;
        try {
            port = Integer.parseInt(parts[3]);
        } catch (NumberFormatException exception) {
            sendJson(exchange, 404, "{\"code\":404,\"message\":\"not found\"}");
            return;
        }
        SandboxState sandbox = sandboxes.get(sandboxId);
        if (sandbox == null) {
            sendJson(exchange, 404, "{\"code\":404,\"message\":\"sandbox not found\"}");
            return;
        }
        boolean validHeaders = sandboxId.equals(request.header("E2b-Sandbox-Id"))
                && Integer.toString(port).equals(request.header("E2b-Sandbox-Port"))
                && Objects.equals(sandbox.envdAccessToken, request.header("X-Access-Token"));
        if (!validHeaders) {
            sendJson(exchange, 401, "{\"code\":401,\"message\":\"invalid sandbox access token\"}");
            return;
        }
        if (port == 49999 && "execute".equals(parts[4]) && "POST".equals(request.method())) {
            handleExecute(exchange, request);
            return;
        }
        if (port == 49983 && "files".equals(parts[4])) {
            handleFiles(exchange, request, sandboxId);
            return;
        }
        sendJson(exchange, 404, "{\"code\":404,\"message\":\"not found\"}");
    }

    private void handleExecute(HttpExchange exchange, RecordedRequest request) throws IOException {
        JsonNode body = parseBody(request);
        String code = text(body, "code");
        if ("TRIGGER_EXECUTION_TIMEOUT".equals(code)) {
            try {
                Thread.sleep(3000);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return;
            }
            sendJson(exchange, 200, "");
            return;
        }
        if ("TRIGGER_REMOTE_UNAVAILABLE".equals(code)) {
            sendJson(exchange, 503, "{\"code\":503,\"message\":\"provider is unavailable\"}");
            return;
        }
        if (code.contains(COMMAND_SENTINEL)) {
            sendNdjson(exchange, List.of(commandMessage(code)));
            return;
        }
        if ("TRIGGER_INTERPRETER_ERROR".equals(code)) {
            List<String> lines = new ArrayList<>();
            lines.add(jsonLine(Map.of("type", "stdout", "text", "before\n")));
            Map<String, Object> error = new LinkedHashMap<>();
            error.put("type", "error");
            error.put("name", "ZeroDivisionError");
            error.put("value", "division by zero");
            error.put("traceback", "Traceback (most recent call last):\n  File \"<stdin>\", line 1");
            lines.add(jsonLine(error));
            lines.add(jsonLine(Map.of("type", "number_of_executions", "execution_count", 4)));
            sendNdjson(exchange, lines);
            return;
        }
        if ("TRIGGER_OUTPUT_TRUNCATION".equals(code)) {
            List<String> lines = new ArrayList<>();
            lines.add(jsonLine(Map.of("type", "stdout", "text", "x".repeat(1500))));
            lines.add(jsonLine(Map.of("type", "stderr", "text", "z".repeat(1200))));
            lines.add(jsonLine(Map.of("type", "number_of_executions", "execution_count", 2)));
            sendNdjson(exchange, lines);
            return;
        }
        List<String> lines = new ArrayList<>();
        lines.add(jsonLine(Map.of("type", "stdout", "text", "hello\n")));
        lines.add(jsonLine(Map.of("type", "stdout", "text", "world\n")));
        lines.add(jsonLine(Map.of("type", "stderr", "text", "warn\n")));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("type", "result");
        result.put("text", "42");
        result.put("is_main_result", true);
        result.put("data", Map.of("text/plain", "42"));
        lines.add(jsonLine(result));
        lines.add(jsonLine(Map.of("type", "number_of_executions", "execution_count", 3)));
        sendNdjson(exchange, lines);
    }

    private String commandMessage(String code) {
        boolean timedOut = code.contains("timeout-command");
        boolean failed = code.contains("fail-exit-3");
        boolean big = code.contains("big-output-command");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("exitCode", timedOut ? null : (failed ? 3 : 0));
        if (timedOut) {
            payload.put("stdout", "partial\n");
            payload.put("stderr", "timed out\n");
        } else if (big) {
            payload.put("stdout", "y".repeat(1000));
            payload.put("stderr", "");
        } else if (failed) {
            payload.put("stdout", "partial\n");
            payload.put("stderr", "command failed\n");
        } else if (code.contains("echo hello-command")) {
            payload.put("stdout", "hello-command\n");
            payload.put("stderr", "");
        } else {
            payload.put("stdout", "command-ok\n");
            payload.put("stderr", "");
        }
        payload.put("stdoutTruncated", big);
        payload.put("stderrTruncated", false);
        payload.put("timedOut", timedOut);
        try {
            String line = COMMAND_SENTINEL + JSON.writeValueAsString(payload);
            return jsonLine(Map.of("type", "stdout", "text", line + "\n"));
        } catch (JacksonException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private void handleFiles(HttpExchange exchange, RecordedRequest request, String sandboxId) throws IOException {
        String target = queryParameter(request.rawQuery(), "path");
        if (target == null) {
            sendJson(exchange, 400, "{\"code\":400,\"message\":\"path is required\"}");
            return;
        }
        String key = sandboxId + "::" + target;
        if ("GET".equals(request.method())) {
            byte[] content = files.get(key);
            if (content == null) {
                sendJson(exchange, 404, "{\"code\":404,\"message\":\"file not found\"}");
                return;
            }
            sendBytes(exchange, 200, "text/plain; charset=utf-8", content);
            return;
        }
        if ("POST".equals(request.method())) {
            files.put(key, request.body());
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("name", target.substring(target.lastIndexOf('/') + 1));
            entry.put("path", target);
            entry.put("type", "file");
            sendJson(exchange, 200, JSON.writeValueAsString(List.of(entry)));
            return;
        }
        sendJson(exchange, 405, "{\"code\":405,\"message\":\"method not allowed\"}");
    }

    private Map<String, Object> sandboxJson(SandboxState sandbox, boolean includeTokens) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sandboxID", sandbox.sandboxId);
        payload.put("templateID", sandbox.templateId);
        payload.put("envdVersion", "0.1.0");
        payload.put("state", sandbox.state);
        payload.put("domain", "ap-guangzhou.tencentags.com");
        payload.put("expiresAt", "2027-01-01T00:00:00Z");
        if (includeTokens) {
            payload.put("envdAccessToken", sandbox.envdAccessToken);
            payload.put("trafficAccessToken", sandbox.trafficAccessToken);
        }
        return payload;
    }

    private static String jsonLine(Object value) {
        try {
            return JSON.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static void sendNdjson(HttpExchange exchange, List<String> lines) throws IOException {
        String body = String.join("\n", lines) + "\n";
        sendText(exchange, 200, "application/x-ndjson", body);
    }

    private static JsonNode parseBody(RecordedRequest request) throws IOException {
        if (request.body().length == 0) {
            return JSON.readTree("{}");
        }
        try {
            return JSON.readTree(request.body());
        } catch (JacksonException exception) {
            throw new IOException("invalid JSON request body", exception);
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.stringValue();
    }

    private static String queryParameter(String rawQuery, String name) {
        if (rawQuery == null) {
            return null;
        }
        for (String part : rawQuery.split("&")) {
            int separator = part.indexOf('=');
            if (separator < 0) {
                continue;
            }
            String key = URLDecoder.decode(part.substring(0, separator), StandardCharsets.UTF_8);
            if (name.equals(key)) {
                return URLDecoder.decode(part.substring(separator + 1), StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    private static void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        sendText(exchange, status, "application/json", body);
    }

    private static void sendText(HttpExchange exchange, int status, String contentType, String body) throws IOException {
        sendBytes(exchange, status, contentType, body.getBytes(StandardCharsets.UTF_8));
    }

    private static void sendBytes(HttpExchange exchange, int status, String contentType, byte[] body) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", contentType);
        if (body.length == 0) {
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
            return;
        }
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(body);
        }
        exchange.close();
    }

    private static void sendEmpty(HttpExchange exchange, int status) throws IOException {
        exchange.sendResponseHeaders(status, -1);
        exchange.close();
    }

    private static void sendQuietly(HttpExchange exchange, int status, String body) {
        try {
            sendJson(exchange, status, body);
        } catch (IOException ignored) {
        }
    }

    record RecordedRequest(
            String method, String path, String rawQuery, Map<String, String> headers, byte[] body) {
        String header(String name) {
            return headers.get(name.toLowerCase(Locale.ROOT));
        }

        String bodyText() {
            return new String(body, StandardCharsets.UTF_8);
        }

        JsonNode json() {
            try {
                return JSON.readTree(body);
            } catch (JacksonException exception) {
                throw new IllegalStateException(exception);
            }
        }
    }

    private static final class SandboxState {
        private final String sandboxId;
        private final String templateId;
        private String envdAccessToken;
        private String trafficAccessToken;
        private String state = "running";

        private SandboxState(String sandboxId, String templateId) {
            this.sandboxId = sandboxId;
            this.templateId = templateId;
        }
    }
}
