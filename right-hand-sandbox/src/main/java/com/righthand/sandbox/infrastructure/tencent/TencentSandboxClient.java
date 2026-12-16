package com.righthand.sandbox.infrastructure.tencent;

import com.righthand.sandbox.config.SandboxSettings;
import com.righthand.sandbox.domain.SandboxDomainException;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class TencentSandboxClient {
    public static final int CODE_INTERPRETER_PORT = 49999;
    public static final int FILES_PORT = 49983;
    private static final int MAX_REMOTE_MESSAGE_LENGTH = 240;
    private final SandboxSettings settings;
    private final TencentSandboxControlPlane controlPlane;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public TencentSandboxClient(
            SandboxSettings settings,
            TencentSandboxControlPlane controlPlane,
            ObjectMapper objectMapper) {
        this.settings = settings;
        this.controlPlane = controlPlane;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(Math.min(settings.requestTimeoutMs(), 10_000L)))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public TencentSandboxInfo createSandbox(String template, int timeoutSeconds) {
        return controlPlane.createSandbox(template, timeoutSeconds);
    }

    public TencentSandboxInfo getSandbox(String sandboxId) {
        return controlPlane.getSandbox(sandboxId);
    }

    public boolean killSandbox(String sandboxId) {
        return controlPlane.killSandbox(sandboxId);
    }

    public void pauseSandbox(String sandboxId) {
        controlPlane.pauseSandbox(sandboxId);
    }

    public Optional<TencentSandboxInfo> resumeSandbox(String sandboxId, int timeoutSeconds) {
        return controlPlane.resumeSandbox(sandboxId, timeoutSeconds);
    }

    public void setTimeout(String sandboxId, int timeoutSeconds) {
        controlPlane.setTimeout(sandboxId, timeoutSeconds);
    }

    public SandboxCodeResult runCode(
            String sandboxId,
            String envdAccessToken,
            String trafficAccessToken,
            String domain,
            String code,
            String language,
            String contextId,
            Map<String, String> envVars,
            int outputCharLimit) {
        if (outputCharLimit < 1) {
            throw new IllegalArgumentException("outputCharLimit must be positive.");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        if (StringUtils.hasText(language)) {
            body.put("language", language);
        }
        if (StringUtils.hasText(contextId)) {
            body.put("context_id", contextId);
        }
        if (envVars != null && !envVars.isEmpty()) {
            body.put("env_vars", envVars);
        }
        String url = settings.envdUrl(sandboxId, domain, CODE_INTERPRETER_PORT) + "/execute";
        HttpRequest request = envdRequest(url, sandboxId, CODE_INTERPRETER_PORT, envdAccessToken, trafficAccessToken)
                .timeout(Duration.ofMillis(settings.executionTimeoutMs()))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(writeJson(body), StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response = sendEnvd(request);
        ensureSuccessful(response);
        return parseNdjson(response.body(), outputCharLimit);
    }

    public String readFile(
            String sandboxId,
            String envdAccessToken,
            String trafficAccessToken,
            String domain,
            String path) {
        String url = settings.envdUrl(sandboxId, domain, FILES_PORT)
                + "/files?path=" + URLEncoder.encode(path, StandardCharsets.UTF_8);
        HttpRequest request = envdRequest(url, sandboxId, FILES_PORT, envdAccessToken, trafficAccessToken)
                .timeout(Duration.ofMillis(settings.executionTimeoutMs()))
                .GET()
                .build();
        HttpResponse<byte[]> response = sendEnvdBytes(request);
        byte[] body = response.body() == null ? new byte[0] : response.body();
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw remoteFailure(response.statusCode(), new String(body, StandardCharsets.UTF_8));
        }
        if (body.length > settings.maxFileBytes()) {
            throw new SandboxDomainException(
                    "SANDBOX_FILE_TOO_LARGE",
                    "Sandbox file exceeds the maximum size of " + settings.maxFileBytes() + " bytes.");
        }
        return new String(body, StandardCharsets.UTF_8);
    }

    public int writeFile(
            String sandboxId,
            String envdAccessToken,
            String trafficAccessToken,
            String domain,
            String path,
            String content) {
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        String url = settings.envdUrl(sandboxId, domain, FILES_PORT)
                + "/files?path=" + URLEncoder.encode(path, StandardCharsets.UTF_8);
        HttpRequest request = envdRequest(url, sandboxId, FILES_PORT, envdAccessToken, trafficAccessToken)
                .timeout(Duration.ofMillis(settings.executionTimeoutMs()))
                .header("Content-Type", "application/octet-stream")
                .POST(HttpRequest.BodyPublishers.ofByteArray(bytes))
                .build();
        HttpResponse<String> response = sendEnvd(request);
        ensureSuccessful(response);
        return bytes.length;
    }

    private HttpRequest.Builder envdRequest(
            String url,
            String sandboxId,
            int port,
            String envdAccessToken,
            String trafficAccessToken) {
        HttpRequest.Builder builder;
        try {
            builder = HttpRequest.newBuilder(URI.create(url));
        } catch (IllegalArgumentException exception) {
            throw new SandboxDomainException(
                    "SANDBOX_INVALID_RESPONSE", "Sandbox URL could not be constructed.", exception);
        }
        builder.header("E2b-Sandbox-Id", sandboxId).header("E2b-Sandbox-Port", Integer.toString(port));
        if (StringUtils.hasText(envdAccessToken)) {
            builder.header("X-Access-Token", envdAccessToken);
        }
        if (StringUtils.hasText(trafficAccessToken)) {
            builder.header("E2B-Traffic-Access-Token", trafficAccessToken);
        }
        return builder;
    }

    private HttpResponse<String> sendEnvd(HttpRequest request) {
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpTimeoutException exception) {
            throw new SandboxDomainException(
                    "SANDBOX_EXECUTION_TIMEOUT", "The sandbox execution request timed out.", exception);
        } catch (IOException exception) {
            throw new SandboxDomainException(
                    "SANDBOX_UNAVAILABLE", "The sandbox execution endpoint could not be reached.", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new SandboxDomainException(
                    "SANDBOX_UNAVAILABLE", "The sandbox execution request was interrupted.", exception);
        }
    }

    private HttpResponse<byte[]> sendEnvdBytes(HttpRequest request) {
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
        } catch (HttpTimeoutException exception) {
            throw new SandboxDomainException(
                    "SANDBOX_EXECUTION_TIMEOUT", "The sandbox execution request timed out.", exception);
        } catch (IOException exception) {
            throw new SandboxDomainException(
                    "SANDBOX_UNAVAILABLE", "The sandbox execution endpoint could not be reached.", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new SandboxDomainException(
                    "SANDBOX_UNAVAILABLE", "The sandbox execution request was interrupted.", exception);
        }
    }

    private void ensureSuccessful(HttpResponse<String> response) {
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw remoteFailure(response.statusCode(), response.body());
        }
    }

    private RuntimeException remoteFailure(int statusCode, String responseBody) {
        if (statusCode == 404) {
            return new NotFoundException(
                    "SANDBOX_REMOTE_NOT_FOUND", "The sandbox was not found by the provider.");
        }
        if (statusCode == 409) {
            return new ConflictException(
                    "SANDBOX_REMOTE_CONFLICT", "The sandbox provider reported a state conflict.");
        }
        if (statusCode == 400 || statusCode == 422) {
            String message = remoteMessage(responseBody);
            if (message == null) {
                return new SandboxDomainException("SANDBOX_UPSTREAM_REJECTED", "The sandbox provider rejected the request.");
            }
            return new SandboxDomainException(
                    "SANDBOX_UPSTREAM_REJECTED", "The sandbox provider rejected the request: " + message);
        }
        if (statusCode == 401 || statusCode == 403) {
            return new SandboxDomainException(
                    "SANDBOX_UPSTREAM_AUTH_FAILED", "The sandbox provider rejected the configured credentials.");
        }
        if (statusCode == 429) {
            return new SandboxDomainException(
                    "SANDBOX_RATE_LIMITED", "The sandbox provider rate limit was reached. Retry later.");
        }
        if (statusCode >= 500) {
            return new SandboxDomainException(
                    "SANDBOX_UPSTREAM_UNAVAILABLE", "The sandbox provider is unavailable (HTTP " + statusCode + ").");
        }
        return new SandboxDomainException(
                "SANDBOX_UPSTREAM_ERROR", "The sandbox provider returned HTTP " + statusCode + ".");
    }

    private String remoteMessage(String responseBody) {
        if (!StringUtils.hasText(responseBody)) {
            return null;
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(responseBody);
        } catch (JacksonException exception) {
            return null;
        }
        if (root == null || !root.isObject()) {
            return null;
        }
        String message = stringOrNull(root.get("message"));
        if (message == null) {
            JsonNode error = root.get("error");
            if (error != null && error.isString()) {
                message = error.stringValue();
            } else if (error != null && error.isObject()) {
                message = stringOrNull(error.get("message"));
                if (message == null) {
                    message = stringOrNull(error.get("code"));
                }
            }
        }
        if (message == null) {
            return null;
        }
        String cleaned = message.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ').strip();
        if (cleaned.isEmpty()) {
            return null;
        }
        return cleaned.length() > MAX_REMOTE_MESSAGE_LENGTH
                ? cleaned.substring(0, MAX_REMOTE_MESSAGE_LENGTH) + "..."
                : cleaned;
    }

    private SandboxCodeResult parseNdjson(String responseBody, int outputCharLimit) {
        LimitedOutput stdout = new LimitedOutput(outputCharLimit);
        LimitedOutput stderr = new LimitedOutput(outputCharLimit);
        List<JsonNode> results = new ArrayList<>();
        JsonNode error = null;
        Integer executionCount = null;
        if (responseBody != null) {
            for (String rawLine : responseBody.split("\\R")) {
                String line = rawLine.strip();
                if (line.isEmpty()) {
                    continue;
                }
                JsonNode message;
                try {
                    message = objectMapper.readTree(line);
                } catch (JacksonException exception) {
                    throw new SandboxDomainException(
                            "SANDBOX_INVALID_RESPONSE", "Sandbox execution response contains invalid JSON.", exception);
                }
                if (message == null || !message.isObject()) {
                    throw new SandboxDomainException(
                            "SANDBOX_INVALID_RESPONSE", "Sandbox execution response line must be a JSON object.");
                }
                JsonNode typeNode = message.get("type");
                if (typeNode == null || !typeNode.isString()) {
                    throw new SandboxDomainException(
                            "SANDBOX_INVALID_RESPONSE", "Sandbox execution response line is missing its type.");
                }
                switch (typeNode.stringValue()) {
                    case "stdout" -> stdout.append(stringOrNull(message.get("text")));
                    case "stderr" -> stderr.append(stringOrNull(message.get("text")));
                    case "result" -> results.add(message);
                    case "error" -> error = message;
                    case "number_of_executions" -> {
                        JsonNode count = message.get("execution_count");
                        if (count != null && count.isIntegralNumber()) {
                            executionCount = count.intValue();
                        }
                    }
                    default -> {
                    }
                }
            }
        }
        return new SandboxCodeResult(
                stdout.value(),
                stdout.truncated(),
                stderr.value(),
                stderr.truncated(),
                results,
                error,
                executionCount);
    }

    private static String stringOrNull(JsonNode node) {
        return node != null && node.isString() ? node.stringValue() : null;
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Sandbox request could not be serialized.", exception);
        }
    }

    private static final class LimitedOutput {
        private final StringBuilder output = new StringBuilder();
        private final int limit;
        private boolean truncated;

        private LimitedOutput(int limit) {
            this.limit = limit;
        }

        private void append(String text) {
            if (text == null || text.isEmpty()) {
                return;
            }
            int remaining = limit - output.length();
            if (remaining <= 0) {
                truncated = true;
                return;
            }
            if (text.length() > remaining) {
                output.append(text, 0, remaining);
                truncated = true;
            } else {
                output.append(text);
            }
        }

        private String value() {
            return output.toString();
        }

        private boolean truncated() {
            return truncated;
        }
    }
}
