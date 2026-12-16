package com.righthand.server;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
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

final class MockTencentAgsApiServer implements AutoCloseable {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final HttpServer server;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final AtomicInteger sequence = new AtomicInteger();
    private final AtomicInteger tokenSequence = new AtomicInteger();
    private final List<RecordedRequest> requests = Collections.synchronizedList(new ArrayList<>());
    private final Map<String, SandboxState> sandboxes = new ConcurrentHashMap<>();

    private MockTencentAgsApiServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.setExecutor(executor);
        server.start();
    }

    static MockTencentAgsApiServer start() {
        try {
            return new MockTencentAgsApiServer();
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

    List<RecordedRequest> actions(String action) {
        return requests().stream()
                .filter(request -> action.equals(request.header("X-TC-Action")))
                .toList();
    }

    String envdAccessToken(String sandboxId) {
        return requireSandbox(sandboxId).envdAccessToken;
    }

    String trafficAccessToken(String sandboxId) {
        return requireSandbox(sandboxId).trafficAccessToken;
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
            if ("POST".equals(request.method()) && request.path().equals("/")) {
                handleAction(exchange, request);
                return;
            }
            sendJson(exchange, 404, "{\"code\":404,\"message\":\"not found\"}");
        } catch (Exception exception) {
            sendQuietly(exchange, 500, "{\"code\":500,\"message\":\"mock failure\"}");
        }
    }

    private void handleAction(HttpExchange exchange, RecordedRequest request) throws IOException {
        String action = request.header("X-TC-Action");
        if (action == null) {
            sendJson(exchange, 400, "{\"code\":400,\"message\":\"missing action\"}");
            return;
        }
        switch (action) {
            case "StartSandboxInstance" -> handleStart(exchange, request);
            case "AcquireSandboxInstanceToken" -> handleAcquireToken(exchange, request);
            case "DescribeSandboxInstances" -> handleDescribe(exchange, request);
            case "PauseSandboxInstance" -> handlePause(exchange, request);
            case "ResumeSandboxInstance" -> handleResume(exchange, request);
            case "UpdateSandboxInstance" -> handleUpdate(exchange, request);
            case "StopSandboxInstance" -> handleStop(exchange, request);
            default -> sendApiError(exchange, "UnsupportedOperation." + action, "unsupported action");
        }
    }

    private void handleStart(HttpExchange exchange, RecordedRequest request) throws IOException {
        JsonNode body = request.json();
        String toolName = text(body, "ToolName");
        if ("sdk-rejected-template".equals(toolName)) {
            sendApiError(exchange, "InvalidParameterValue.ToolName", "template is not available");
            return;
        }
        if ("sdk-missing-template".equals(toolName)) {
            sendApiError(exchange, "ResourceNotFound.SandboxTool", "template not found");
            return;
        }
        if ("sdk-auth-template".equals(toolName)) {
            sendApiError(exchange, "AuthFailure.SignatureFailure", "signature check failed");
            return;
        }
        if ("sdk-unavailable-template".equals(toolName)) {
            sendApiError(exchange, "InternalError.InternalError", "provider is busy");
            return;
        }
        if (toolName == null || toolName.isBlank()) {
            sendApiError(exchange, "MissingParameter.ToolName", "ToolName is required");
            return;
        }
        int timeoutSeconds = parseTimeout(text(body, "Timeout"));
        if (timeoutSeconds < 0) {
            sendApiError(exchange, "InvalidParameterValue.Timeout", "Timeout is invalid");
            return;
        }
        String instanceId = "ags-" + sequence.incrementAndGet();
        SandboxState sandbox = new SandboxState(instanceId, toolName, timeoutSeconds);
        if ("sdk-starting-template".equals(toolName)) {
            sandbox.status = "STARTING";
        }
        sandboxes.put(instanceId, sandbox);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("Instance", instanceJson(sandbox));
        sendApiSuccess(exchange, response);
    }

    private void handleAcquireToken(HttpExchange exchange, RecordedRequest request) throws IOException {
        String instanceId = text(request.json(), "InstanceId");
        SandboxState sandbox = sandboxes.get(instanceId);
        if (sandbox == null) {
            sendApiError(exchange, "ResourceNotFound.SandboxInstance", "sandbox instance not found");
            return;
        }
        int tokenId = tokenSequence.incrementAndGet();
        sandbox.envdAccessToken = "sdk-envd-token-" + tokenId;
        sandbox.trafficAccessToken = "sdk-traffic-token-" + tokenId;
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("Token", sandbox.envdAccessToken);
        response.put("TrafficToken", sandbox.trafficAccessToken);
        response.put("ExpiresAt", Instant.now().plusSeconds(sandbox.timeoutSeconds).toString());
        sendApiSuccess(exchange, response);
    }

    private void handleDescribe(HttpExchange exchange, RecordedRequest request) throws IOException {
        JsonNode ids = request.json().get("InstanceIds");
        List<Map<String, Object>> instances = new ArrayList<>();
        if (ids != null && ids.isArray()) {
            for (JsonNode id : ids) {
                SandboxState sandbox = sandboxes.get(id.stringValue());
                if (sandbox != null) {
                    if ("STARTING".equals(sandbox.status)) {
                        sandbox.status = "RUNNING";
                    }
                    instances.add(instanceJson(sandbox));
                }
            }
        }
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("InstanceSet", instances);
        sendApiSuccess(exchange, response);
    }

    private void handlePause(HttpExchange exchange, RecordedRequest request) throws IOException {
        SandboxState sandbox = findSandboxForAction(exchange, request);
        if (sandbox == null) {
            return;
        }
        sandbox.status = "PAUSED";
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("InstanceStatus", sandbox.status);
        sendApiSuccess(exchange, response);
    }

    private void handleResume(HttpExchange exchange, RecordedRequest request) throws IOException {
        SandboxState sandbox = findSandboxForAction(exchange, request);
        if (sandbox == null) {
            return;
        }
        int timeoutSeconds = parseTimeout(text(request.json(), "Timeout"));
        if (timeoutSeconds >= 0) {
            sandbox.timeoutSeconds = timeoutSeconds;
        }
        sandbox.status = "RUNNING";
        sendApiSuccess(exchange, Map.of());
    }

    private void handleUpdate(HttpExchange exchange, RecordedRequest request) throws IOException {
        SandboxState sandbox = findSandboxForAction(exchange, request);
        if (sandbox == null) {
            return;
        }
        int timeoutSeconds = parseTimeout(text(request.json(), "Timeout"));
        if (timeoutSeconds < 0) {
            sendApiError(exchange, "InvalidParameterValue.Timeout", "Timeout is invalid");
            return;
        }
        sandbox.timeoutSeconds = timeoutSeconds;
        sendApiSuccess(exchange, Map.of());
    }

    private void handleStop(HttpExchange exchange, RecordedRequest request) throws IOException {
        SandboxState sandbox = findSandboxForAction(exchange, request);
        if (sandbox == null) {
            return;
        }
        sandbox.status = "STOPPED";
        sendApiSuccess(exchange, Map.of());
    }

    private SandboxState findSandboxForAction(HttpExchange exchange, RecordedRequest request) throws IOException {
        String instanceId = text(request.json(), "InstanceId");
        SandboxState sandbox = sandboxes.get(instanceId);
        if (sandbox == null) {
            sendApiError(exchange, "ResourceNotFound.SandboxInstance", "sandbox instance not found");
        }
        return sandbox;
    }

    private Map<String, Object> instanceJson(SandboxState sandbox) {
        Map<String, Object> instance = new LinkedHashMap<>();
        instance.put("InstanceId", sandbox.instanceId);
        instance.put("ToolId", "tool-" + sandbox.instanceId);
        instance.put("ToolName", sandbox.toolName);
        instance.put("Status", sandbox.status);
        instance.put("TimeoutSeconds", sandbox.timeoutSeconds);
        instance.put("ExpiresAt", Instant.now().plusSeconds(sandbox.timeoutSeconds).toString());
        instance.put("AuthMode", "TOKEN");
        return instance;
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
                && Objects.equals(sandbox.envdAccessToken, request.header("X-Access-Token"))
                && Objects.equals(sandbox.trafficAccessToken, request.header("E2B-Traffic-Access-Token"));
        if (!validHeaders) {
            sendJson(exchange, 401, "{\"code\":401,\"message\":\"invalid sandbox access token\"}");
            return;
        }
        if (port == 49999 && "execute".equals(parts[4]) && "POST".equals(request.method())) {
            List<String> lines = List.of(
                    JSON.writeValueAsString(Map.of("type", "stdout", "text", "sdk-hello\n")),
                    JSON.writeValueAsString(Map.of("type", "result", "text", "42", "is_main_result", true)),
                    JSON.writeValueAsString(Map.of("type", "number_of_executions", "execution_count", 1)));
            sendText(exchange, 200, "application/x-ndjson", String.join("\n", lines) + "\n");
            return;
        }
        sendJson(exchange, 404, "{\"code\":404,\"message\":\"not found\"}");
    }

    private static int parseTimeout(String value) {
        if (value == null || value.length() < 2 || !value.endsWith("s")) {
            return -1;
        }
        try {
            return Integer.parseInt(value.substring(0, value.length() - 1));
        } catch (NumberFormatException exception) {
            return -1;
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() ? null : value.stringValue();
    }

    private void sendApiSuccess(HttpExchange exchange, Map<String, Object> fields) throws IOException {
        Map<String, Object> response = new LinkedHashMap<>(fields);
        response.put("RequestId", "mock-request-" + sequence.incrementAndGet());
        sendApiResponse(exchange, response);
    }

    private void sendApiError(HttpExchange exchange, String code, String message) throws IOException {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("Code", code);
        error.put("Message", message);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("Error", error);
        response.put("RequestId", "mock-request-" + sequence.incrementAndGet());
        sendApiResponse(exchange, response);
    }

    private void sendApiResponse(HttpExchange exchange, Map<String, Object> response) throws IOException {
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("Response", response);
        exchange.getResponseHeaders().set("X-TC-RequestId", "mock-request-header-" + sequence.get());
        sendText(exchange, 200, "application/json", JSON.writeValueAsString(envelope));
    }

    private SandboxState requireSandbox(String sandboxId) {
        SandboxState sandbox = sandboxes.get(sandboxId);
        if (sandbox == null) {
            throw new IllegalArgumentException("Unknown sandbox " + sandboxId);
        }
        return sandbox;
    }

    private static void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        sendText(exchange, status, "application/json", body);
    }

    private static void sendText(HttpExchange exchange, int status, String contentType, String body) throws IOException {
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

    record RecordedRequest(
            String method, String path, String rawQuery, Map<String, String> headers, byte[] body) {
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

    private static final class SandboxState {
        private final String instanceId;
        private final String toolName;
        private int timeoutSeconds;
        private String status = "RUNNING";
        private String envdAccessToken;
        private String trafficAccessToken;

        private SandboxState(String instanceId, String toolName, int timeoutSeconds) {
            this.instanceId = instanceId;
            this.toolName = toolName;
            this.timeoutSeconds = timeoutSeconds;
        }
    }
}
