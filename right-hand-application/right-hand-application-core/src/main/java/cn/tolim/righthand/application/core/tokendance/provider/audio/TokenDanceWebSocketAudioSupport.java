package cn.tolim.righthand.application.core.tokendance.provider.audio;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.SubmitTimeoutResolver;
import cn.tolim.righthand.application.core.media.util.AudioDurationProber;
import cn.tolim.righthand.application.core.media.util.WaveAudioAssembler;
import cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody;
import cn.tolim.righthand.application.core.tokendance.provider.common.DefaultTokenDanceTransport;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDancePayloadSupport;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.communal.utils.spring.SpringUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class TokenDanceWebSocketAudioSupport {
    public static final String ARK_PROTOCOL = "tokendance:ark:tts_ws";

    private static final String ARK_PATH = "/gateway/ark/v3/tts/bidirection";
    private static final int DEFAULT_TIMEOUT_MS = 300_000;
    private static final int CONNECT_TIMEOUT_MS = 30_000;
    private static final int MAX_AUDIO_BYTES = 96 * 1024 * 1024;
    private static final int MAX_CONTROL_MESSAGE_CHARS = MAX_AUDIO_BYTES * 2 + 1024 * 1024;
    private static final int MAX_BINARY_MESSAGE_BYTES = MAX_AUDIO_BYTES + 1024 * 1024;
    private static final int MAX_CONTROL_MESSAGES = 10_000;
    private static final int MAX_JSON_REQUEST_BYTES = 2 * 1024 * 1024;
    private static final int INBOUND_QUEUE_CAPACITY = 8;
    private static final int PCM_BYTES_PER_SAMPLE = 2;

    private static final int ARK_FULL_CLIENT_REQUEST = 0x1;
    private static final int ARK_FULL_SERVER_RESPONSE = 0x9;
    private static final int ARK_AUDIO_ONLY_RESPONSE = 0xb;
    private static final int ARK_ERROR_RESPONSE = 0xf;
    private static final int ARK_WITH_EVENT = 0x4;
    private static final int ARK_JSON_SERIALIZATION = 0x1;
    private static final int ARK_START_CONNECTION = 1;
    private static final int ARK_CONNECTION_STARTED = 50;
    private static final int ARK_CONNECTION_FAILED = 51;
    private static final int ARK_START_SESSION = 100;
    private static final int ARK_FINISH_SESSION = 102;
    private static final int ARK_SESSION_STARTED = 150;
    private static final int ARK_SESSION_FINISHED = 152;
    private static final int ARK_SESSION_FAILED = 153;
    private static final int ARK_TASK_REQUEST = 200;

    private static final Set<String> PROTOCOLS = Set.of(ARK_PROTOCOL);
    private static final Set<String> ARK_FORMATS = Set.of("mp3", "wav", "pcm", "ogg_opus");
    private static final Set<Integer> ARK_SAMPLE_RATES = Set.of(8000, 16000, 22050, 24000, 32000, 44100, 48000);
    private static final Set<String> ARK_OPTION_KEYS = Set.of("silenceDurationMs");
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private TokenDanceWebSocketAudioSupport() {}

    public static void validate(AiModelConfigVo config, MediaAudioGenerateRequest request) {
        if (config == null || request == null || !PROTOCOLS.contains(trim(config.getProtocol()))) {
            fail(
                    "protocol or request missing",
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.2"));
        }
        TokenDancePayloadSupport.requireModel(
                config, Set.of(config.getProtocol().trim()));
        if (request.isPreviewMode()) {
            fail(
                    "preview bypasses task",
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.1"));
        }
        if (StrUtil.isBlank(request.getTtsText()) || StrUtil.isBlank(request.getVoiceCode())) {
            fail(
                    "text or voice missing",
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.4"));
        }
        range(
                request.getSpeechRate(),
                -50,
                100,
                Messages.get("error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.15"));
        range(
                request.getLoudnessRate(),
                -50,
                100,
                Messages.get("error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.16"));
        range(
                request.getPitch(),
                -12,
                12,
                Messages.get("error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.17"));
        validateArk(config, request);
        try {
            ModelConfiguredRequestBody.apply(config, arkStart(request), request);
        } catch (ServiceException exception) {
            throw exception;
        } catch (Exception exception) {
            log.info(
                    Messages.get(
                            "log.application_core.tokendance.provider.audio.token_dance_web_socket_audio_support.1"),
                    exception);
            throw new ServiceException(Messages.get(
                    "error.application_core.tokendance.provider.audio.token_dance_web_socket_audio_support.1"));
        }
    }

    public static ProviderSubmitResult submit(AiModelConfigVo config, MediaAudioGenerateRequest request) {
        return submit(config, request, SpringUtils.getBean(TokenDanceAudioRecoveryStore.class));
    }

    public static ProviderSubmitResult submit(
            AiModelConfigVo config, MediaAudioGenerateRequest request, TokenDanceAudioRecoveryStore recoveryStore) {
        validate(config, request);
        if (recoveryStore == null) {
            throw new ServiceException(Messages.get(
                    "error.application_core.tokendance.provider.audio.token_dance_web_socket_audio_support.2"));
        }
        Deadline deadline = new Deadline(SubmitTimeoutResolver.resolveMs(config, DEFAULT_TIMEOUT_MS));
        return recoveryStore.recoverOrGenerate(config, request, null, () -> {
            try {
                return TokenDanceAudioRecoveryStore.GenerationResult.success(submitArk(config, request, deadline));
            } catch (ExplicitUpstreamFailure failure) {
                return TokenDanceAudioRecoveryStore.GenerationResult.failure(ProviderSubmitResult.builder()
                        .rawResponse(failure.audit())
                        .build());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw exception;
            } catch (ServiceException exception) {
                throw exception;
            } catch (Exception exception) {
                log.warn(Messages.get(
                        "log.application_core.tokendance.provider.audio.token_dance_web_socket_audio_support.2",
                        trim(config.getProtocol()),
                        config.getModelCode(),
                        exception.getClass().getSimpleName()));
                throw exception;
            }
        });
    }

    private static TokenDanceAudioRecoveryStore.GeneratedAudio submitArk(
            AiModelConfigVo config, MediaAudioGenerateRequest request, Deadline deadline) throws Exception {
        String resourceId = TokenDancePayloadSupport.upstreamModel(config, request.getModelName());
        SocketSession session = connect(
                config,
                ARK_PATH,
                Map.of("X-Api-Resource-Id", resourceId, "X-Control-Require-Usage-Tokens-Return", "*"),
                deadline);
        String sessionId = UUID.randomUUID().toString();
        byte[] audio = null;
        boolean handedOff = false;
        try {
            sendBinary(session.socket(), encodeArkClient(ARK_START_CONNECTION, null, Map.of()), deadline);
            ArkCollector collector = new ArkCollector(format(request, "mp3"));
            waitArkEvent(session, ARK_CONNECTION_STARTED, collector, deadline);

            sendBinary(
                    session.socket(),
                    encodeArkClient(
                            ARK_START_SESSION,
                            sessionId,
                            ModelConfiguredRequestBody.apply(config, arkStart(request), request)),
                    deadline);
            waitArkEvent(session, ARK_SESSION_STARTED, collector, deadline);

            sendBinary(
                    session.socket(),
                    encodeArkClient(
                            ARK_TASK_REQUEST,
                            sessionId,
                            Map.of("event", ARK_TASK_REQUEST, "req_params", Map.of("text", request.getTtsText()))),
                    deadline);
            sendBinary(session.socket(), encodeArkClient(ARK_FINISH_SESSION, sessionId, Map.of()), deadline);
            waitArkEvent(session, ARK_SESSION_FINISHED, collector, deadline);
            if (collector.size() == 0) {
                fail(
                        "ark empty audio",
                        Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.10"));
            }
            audio = collector.finish();
            String format = format(request, "mp3");
            validateAudio(audio, format);
            ObjectNode audit = MAPPER.createObjectNode();
            audit.put("protocol", ARK_PROTOCOL);
            audit.put("event", ARK_SESSION_FINISHED);
            if (collector.terminal() != null) {
                audit.set("terminal", collector.terminal());
            }
            addRecovery(audit, session.recoveryAction());
            Map<String, Object> usage = collector.usageCharacters() == null
                    ? Map.of()
                    : Map.of("usage_characters", collector.usageCharacters());
            handedOff = true;
            return new TokenDanceAudioRecoveryStore.GeneratedAudio(
                    audio,
                    format,
                    collector.durationMs() == null ? durationMs(audio, format, request, 24000) : collector.durationMs(),
                    usage,
                    json(audit),
                    null);
        } finally {
            close(session.socket());
            if (!handedOff && audio != null) {
                Arrays.fill(audio, (byte) 0);
            }
        }
    }

    private static SocketSession connect(
            AiModelConfigVo config, String path, Map<String, String> protocolHeaders, Deadline deadline)
            throws Exception {
        URI endpoint = websocketUri(config.getBaseUrl(), path);
        QueueListener listener = new QueueListener();
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(Math.min(CONNECT_TIMEOUT_MS, deadline.remainingMs())))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        WebSocket.Builder builder = client.newWebSocketBuilder()
                .connectTimeout(Duration.ofMillis(Math.min(CONNECT_TIMEOUT_MS, deadline.remainingMs())))
                .header("Authorization", "Bearer " + config.getApiKey().trim())
                .header("X-App-URL", DefaultTokenDanceTransport.APP_URL);
        for (Map.Entry<String, String> header : protocolHeaders.entrySet()) {
            builder.header(header.getKey(), header.getValue());
        }
        try {
            WebSocket socket =
                    builder.buildAsync(endpoint, listener).get(deadline.remainingMs(), TimeUnit.MILLISECONDS);
            return new SocketSession(socket, listener, null);
        } catch (ExecutionException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof WebSocketHandshakeException handshake) {
                HttpResponse<?> response = handshake.getResponse();
                String recovery = response.headers()
                        .firstValue(DefaultTokenDanceTransport.RECOVERY_ACTION_HEADER)
                        .orElse(null);
                ObjectNode audit = MAPPER.createObjectNode();
                audit.put("status", response.statusCode());
                addRecovery(audit, recovery);
                throw new ExplicitUpstreamFailure(json(audit));
            }
            throw exception;
        }
    }

    private static void waitArkEvent(SocketSession session, int expected, ArkCollector collector, Deadline deadline)
            throws Exception {
        for (int count = 0; count < MAX_CONTROL_MESSAGES; count++) {
            Inbound inbound = session.listener().next(deadline);
            if (inbound.error() != null) {
                throw new ExecutionException(inbound.error());
            }
            if (inbound.closed()) {
                fail(
                        "ark closed before terminal",
                        Messages.get(
                                "error.application_core.tokendance.provider.audio.token_dance_audio_provider_client.2"));
            }
            if (inbound.binary() == null) {
                fail(
                        "ark text response",
                        Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.11"));
            }
            ArkFrame frame = decodeArkServer(inbound.binary());
            if (frame.messageType() == ARK_ERROR_RESPONSE) {
                throw new ExplicitUpstreamFailure(arkErrorAudit(frame, session.recoveryAction()));
            }
            if (frame.messageType() == ARK_AUDIO_ONLY_RESPONSE) {
                collector.appendAudio(frame.payload());
            } else if (frame.messageType() != ARK_FULL_SERVER_RESPONSE) {
                fail(
                        "ark message type invalid",
                        Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.11"));
            }
            collector.capture(frame);
            if (frame.event() == ARK_CONNECTION_FAILED || frame.event() == ARK_SESSION_FAILED) {
                throw new ExplicitUpstreamFailure(arkErrorAudit(frame, session.recoveryAction()));
            }
            if (frame.event() == expected) {
                return;
            }
        }
        fail(
                "ark expected event missing",
                Messages.get(
                        "error.application_core.tokendance.provider.audio.token_dance_web_socket_audio_support.6"));
    }

    private static byte[] encodeArkClient(int event, String sessionId, Object payload) throws Exception {
        byte[] session = sessionId == null ? null : sessionId.getBytes(StandardCharsets.UTF_8);
        byte[] json = MAPPER.writeValueAsBytes(payload == null ? Map.of() : payload);
        if (json.length > MAX_JSON_REQUEST_BYTES) {
            fail(
                    "ark request too large",
                    Messages.get("error.application_core.compose.service.impl.episode_timeline_service_impl.6"));
        }
        int size = 4
                + Integer.BYTES
                + (session == null ? 0 : Integer.BYTES + session.length)
                + Integer.BYTES
                + json.length;
        ByteBuffer buffer = ByteBuffer.allocate(size);
        buffer.put((byte) 0x11);
        buffer.put((byte) ((ARK_FULL_CLIENT_REQUEST << 4) | ARK_WITH_EVENT));
        buffer.put((byte) (ARK_JSON_SERIALIZATION << 4));
        buffer.put((byte) 0);
        buffer.putInt(event);
        if (session != null) {
            putBlob(buffer, session);
        }
        putBlob(buffer, json);
        Arrays.fill(json, (byte) 0);
        return buffer.array();
    }

    private static ArkFrame decodeArkServer(byte[] bytes) {
        if (bytes == null || bytes.length < 4) {
            fail(
                    "ark frame too short",
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.11"));
        }
        int headerBytes = (bytes[0] & 0x0f) * 4;
        int version = (bytes[0] >>> 4) & 0x0f;
        int type = (bytes[1] >>> 4) & 0x0f;
        int flags = bytes[1] & 0x0f;
        int compression = bytes[2] & 0x0f;
        if (version != 1 || headerBytes < 4 || headerBytes > bytes.length || compression != 0) {
            fail(
                    "ark frame header invalid",
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.11"));
        }
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        buffer.position(headerBytes);
        Integer errorCode = null;
        Integer sequence = null;
        Integer event = null;
        String scopeId = null;
        if (type == ARK_ERROR_RESPONSE) {
            errorCode = takeInt(buffer);
        } else if (flags == 1 || flags == 3) {
            sequence = takeInt(buffer);
        }
        if (flags == ARK_WITH_EVENT) {
            event = takeInt(buffer);
            if (event == ARK_CONNECTION_STARTED || event == ARK_CONNECTION_FAILED || event == 52) {
                scopeId = utf8(takeBlob(buffer));
            } else {
                scopeId = utf8(takeBlob(buffer));
            }
        }
        byte[] payload = buffer.hasRemaining() ? takeBlob(buffer) : new byte[0];
        if (buffer.hasRemaining()) {
            fail(
                    "ark frame trailing bytes",
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.11"));
        }
        return new ArkFrame(type, flags, sequence, event, errorCode, scopeId, payload, (bytes[2] >>> 4) & 0x0f);
    }

    private static Map<String, Object> arkStart(MediaAudioGenerateRequest request) throws Exception {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("speaker", request.getVoiceCode().trim());
        Map<String, Object> audio = new LinkedHashMap<>();
        audio.put("format", format(request, "mp3"));
        audio.put("sample_rate", request.getSampleRate() == null ? 24000 : request.getSampleRate());
        if (request.getSpeechRate() != null) {
            audio.put("speech_rate", request.getSpeechRate());
        }
        if (request.getLoudnessRate() != null) {
            audio.put("loudness_rate", request.getLoudnessRate());
        }
        params.put("audio_params", audio);
        Map<String, Object> additions = new LinkedHashMap<>();
        if (request.getPitch() != null) {
            additions.put("post_process", Map.of("pitch", request.getPitch()));
        }
        Integer silence = optionIntegerNullable(request, "silenceDurationMs");
        if (silence != null) {
            additions.put("silence_duration", silence);
        }
        if (!additions.isEmpty()) {
            params.put("additions", MAPPER.writeValueAsString(additions));
        }
        return Map.of("req_params", params);
    }

    private static void validateArk(AiModelConfigVo config, MediaAudioGenerateRequest request) {
        if (!ARK_FORMATS.contains(format(request, "mp3"))) {
            fail(
                    "ark format unsupported",
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.3"));
        }
        if (request.getSampleRate() != null && !ARK_SAMPLE_RATES.contains(request.getSampleRate())) {
            fail(
                    "ark sample rate unsupported",
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.6"));
        }
        if (StrUtil.isNotBlank(request.getEmotion()) || request.getEmotionScale() != null) {
            fail(
                    "ark emotion unverified",
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.5"));
        }
        if (Boolean.TRUE.equals(request.getEnableTimestamp())) {
            fail(
                    "ark timestamps unimplemented",
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.7"));
        }
        rejectUnknownOptions(config, request, ARK_OPTION_KEYS);
        Integer silence = optionIntegerNullable(request, "silenceDurationMs");
        if (silence != null && (silence < 0 || silence > 30_000)) {
            fail(
                    "ark silence invalid",
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.8"));
        }
    }

    private static void rejectUnknownOptions(
            AiModelConfigVo config, MediaAudioGenerateRequest request, Set<String> allowed) {
        TokenDancePayloadSupport.rejectUnknownRequestOptions(config, options(request), allowed);
    }

    private static URI websocketUri(String baseUrl, String path) {
        try {
            URI http = URI.create(ProviderEndpointUtils.buildSubmitUrl(baseUrl, path));
            String scheme = switch (http.getScheme().toLowerCase(Locale.ROOT)) {
                case "https" -> "wss";
                case "http" -> "ws";
                default ->
                    throw new IllegalArgumentException(Messages.get(
                            "error.application_core.tokendance.provider.audio.token_dance_web_socket_audio_support.3"));
            };
            return new URI(
                    scheme, http.getUserInfo(), http.getHost(), http.getPort(), http.getPath(), http.getQuery(), null);
        } catch (URISyntaxException | IllegalArgumentException exception) {
            fail("websocket endpoint invalid", Messages.get("error.application_core.agent.agent_model_resolver.4"));
            return null;
        }
    }

    private static void sendBinary(WebSocket socket, byte[] body, Deadline deadline) throws Exception {
        try {
            socket.sendBinary(ByteBuffer.wrap(body), true).get(deadline.remainingMs(), TimeUnit.MILLISECONDS);
        } finally {
            Arrays.fill(body, (byte) 0);
        }
    }

    private static void close(WebSocket socket) {
        if (socket == null) {
            return;
        }
        try {
            socket.sendClose(WebSocket.NORMAL_CLOSURE, "done")
                    .orTimeout(1, TimeUnit.SECONDS)
                    .exceptionally(error -> null)
                    .join();
        } catch (Exception ignored) {
            socket.abort();
        }
    }

    private static void validateAudio(byte[] audio, String format) {
        boolean valid = switch (format) {
            case "mp3" ->
                hasPrefix(audio, 0, "ID3")
                        || audio.length >= 2 && (audio[0] & 0xff) == 0xff && (audio[1] & 0xe0) == 0xe0;
            case "wav" -> hasPrefix(audio, 0, "RIFF") && hasPrefix(audio, 8, "WAVE");
            case "flac" -> hasPrefix(audio, 0, "fLaC");
            case "ogg_opus" -> hasPrefix(audio, 0, "OggS");
            case "pcm" -> (audio.length & 1) == 0;
            default -> false;
        };
        if (!valid) {
            fail(
                    "audio signature mismatch",
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.11"));
        }
    }

    private static Long durationMs(
            byte[] audio, String format, MediaAudioGenerateRequest request, int defaultSampleRate) {
        if ("pcm".equals(format)) {
            int sampleRate = request.getSampleRate() == null ? defaultSampleRate : request.getSampleRate();
            long samples = audio.length / PCM_BYTES_PER_SAMPLE;
            return Math.max(1L, (samples * 1000L + sampleRate - 1L) / sampleRate);
        }
        Integer duration = AudioDurationProber.probeDurationMs(audio);
        return duration == null || duration <= 0 ? null : duration.longValue();
    }

    private static String format(MediaAudioGenerateRequest request, String fallback) {
        return StrUtil.blankToDefault(request.getAudioFormat(), fallback).trim().toLowerCase(Locale.ROOT);
    }

    private static Map<String, Object> options(MediaAudioGenerateRequest request) {
        return request.getOptions() == null ? Map.of() : request.getOptions();
    }

    private static Object option(MediaAudioGenerateRequest request, String key) {
        return options(request).get(key);
    }

    private static Integer optionIntegerNullable(MediaAudioGenerateRequest request, String key) {
        Object raw = option(request, key);
        if (raw == null) {
            return null;
        }
        if (!(raw instanceof Number)) {
            fail(
                    "integer option invalid",
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.12"));
        }
        Number number = (Number) raw;
        if (number.doubleValue() != Math.rint(number.doubleValue())
                || number.longValue() < Integer.MIN_VALUE
                || number.longValue() > Integer.MAX_VALUE) {
            fail(
                    "integer option invalid",
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.12"));
        }
        return number.intValue();
    }

    private static void range(Integer value, int min, int max, String message) {
        if (value != null && (value < min || value > max)) {
            fail("common control outside range", message);
        }
    }

    private static long positiveLong(JsonNode node) {
        return node.isIntegralNumber() && node.longValue() > 0 ? node.longValue() : -1;
    }

    private static long positiveOrZeroLong(JsonNode node) {
        return node.isIntegralNumber() && node.longValue() >= 0 ? node.longValue() : -1;
    }

    private static boolean hasPrefix(byte[] bytes, int offset, String value) {
        if (bytes == null || offset < 0 || bytes.length < offset + value.length()) {
            return false;
        }
        byte[] expected = value.getBytes(StandardCharsets.US_ASCII);
        for (int index = 0; index < expected.length; index++) {
            if (bytes[offset + index] != expected[index]) {
                return false;
            }
        }
        return true;
    }

    private static String trim(String value) {
        return value == null ? null : value.trim().toLowerCase(Locale.ROOT);
    }

    private static String json(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (Exception exception) {
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.11"));
        }
    }

    private static void putBlob(ByteBuffer buffer, byte[] value) {
        buffer.putInt(value.length);
        buffer.put(value);
    }

    private static int takeInt(ByteBuffer buffer) {
        if (buffer.remaining() < Integer.BYTES) {
            fail(
                    "ark integer truncated",
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.11"));
        }
        return buffer.getInt();
    }

    private static byte[] takeBlob(ByteBuffer buffer) {
        int size = takeInt(buffer);
        if (size < 0 || size > buffer.remaining()) {
            fail(
                    "ark blob size invalid",
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.11"));
        }
        byte[] value = new byte[size];
        buffer.get(value);
        return value;
    }

    private static String utf8(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static String arkErrorAudit(ArkFrame frame, String recovery) {
        ObjectNode audit = MAPPER.createObjectNode();
        audit.put("protocol", ARK_PROTOCOL);
        if (frame.event() != null) {
            audit.put("event", frame.event());
        }
        if (frame.errorCode() != null) {
            audit.put("error_code", frame.errorCode());
        }
        JsonNode payload = frame.jsonPayload();
        if (payload != null) {
            audit.set("payload", payload);
        }
        addRecovery(audit, recovery);
        return json(audit);
    }

    private static void addRecovery(ObjectNode audit, String recovery) {
        String safe = StrUtil.trimToNull(recovery);
        if (safe != null && safe.length() <= 64 && safe.indexOf('\r') < 0 && safe.indexOf('\n') < 0) {
            audit.put("tokendance_recovery_action", safe);
        }
    }

    private static void fail(String reason, String message) {
        log.info(Messages.get(
                "log.application_core.tokendance.provider.audio.token_dance_web_socket_audio_support.3", reason));
        throw new ServiceException(message);
    }

    private record SocketSession(WebSocket socket, QueueListener listener, String recoveryAction) {}

    private record Inbound(String text, byte[] binary, Throwable error, boolean closed) {
        private static Inbound text(String text) {
            return new Inbound(text, null, null, false);
        }

        private static Inbound binary(byte[] bytes) {
            return new Inbound(null, bytes, null, false);
        }

        private static Inbound error(Throwable error) {
            return new Inbound(null, null, error, false);
        }

        private static Inbound closedEvent() {
            return new Inbound(null, null, null, true);
        }
    }

    private static final class QueueListener implements WebSocket.Listener {
        private final BlockingQueue<Inbound> messages = new ArrayBlockingQueue<>(INBOUND_QUEUE_CAPACITY);
        private final StringBuilder text = new StringBuilder();
        private final ByteArrayOutputStream binary = new ByteArrayOutputStream();
        private volatile WebSocket socket;

        @Override
        public void onOpen(WebSocket webSocket) {
            socket = webSocket;
            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            if ((long) text.length() + data.length() > MAX_CONTROL_MESSAGE_CHARS) {
                reject(new IllegalArgumentException(Messages.get(
                        "error.application_core.tokendance.provider.audio.token_dance_web_socket_audio_support.4")));
                return CompletableFuture.completedFuture(null);
            }
            text.append(data);
            if (last) {
                enqueue(Inbound.text(text.toString()));
                text.setLength(0);
            }
            webSocket.request(1);
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletionStage<?> onBinary(WebSocket webSocket, ByteBuffer data, boolean last) {
            int length = data.remaining();
            if ((long) binary.size() + length > MAX_BINARY_MESSAGE_BYTES) {
                reject(new IllegalArgumentException(Messages.get(
                        "error.application_core.tokendance.provider.audio.token_dance_web_socket_audio_support.5")));
                return CompletableFuture.completedFuture(null);
            }
            byte[] part = new byte[length];
            data.get(part);
            binary.writeBytes(part);
            Arrays.fill(part, (byte) 0);
            if (last) {
                enqueue(Inbound.binary(binary.toByteArray()));
                binary.reset();
            }
            webSocket.request(1);
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            enqueue(Inbound.closedEvent());
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            enqueue(Inbound.error(error));
        }

        private Inbound next(Deadline deadline) throws InterruptedException, TimeoutException {
            Inbound inbound = messages.poll(deadline.remainingMs(), TimeUnit.MILLISECONDS);
            if (inbound == null) {
                throw new TimeoutException("websocket receive timeout");
            }
            return inbound;
        }

        private void reject(Throwable error) {
            enqueue(Inbound.error(error));
            WebSocket current = socket;
            if (current != null) {
                current.abort();
            }
        }

        private void enqueue(Inbound inbound) {
            try {
                messages.put(inbound);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                WebSocket current = socket;
                if (current != null) {
                    current.abort();
                }
            }
        }
    }

    private static final class Deadline {
        private final long deadlineNanos;

        private Deadline(int timeoutMs) {
            deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        }

        private long remainingMs() throws TimeoutException {
            long remaining = deadlineNanos - System.nanoTime();
            if (remaining <= 0) {
                throw new TimeoutException("websocket deadline exceeded");
            }
            return Math.max(1L, TimeUnit.NANOSECONDS.toMillis(remaining));
        }
    }

    private record ArkFrame(
            int messageType,
            int flags,
            Integer sequence,
            Integer event,
            Integer errorCode,
            String scopeId,
            byte[] payload,
            int serialization) {
        private JsonNode jsonPayload() {
            if (payload == null || payload.length == 0 || serialization != ARK_JSON_SERIALIZATION) {
                return null;
            }
            try {
                return MAPPER.readTree(payload);
            } catch (Exception exception) {
                fail(
                        "ark json payload invalid",
                        Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.11"));
                return null;
            }
        }
    }

    private static final class ArkCollector {
        private final ByteArrayOutputStream audio;
        private final WaveAudioAssembler wave;
        private JsonNode terminal;
        private Long usageCharacters;
        private Long durationMs;

        private ArkCollector(String format) {
            wave = "wav".equals(format) ? new WaveAudioAssembler() : null;
            audio = wave == null ? new ByteArrayOutputStream() : null;
        }

        private void appendAudio(byte[] chunk) {
            if (chunk == null || chunk.length == 0) {
                return;
            }
            if (chunk.length > MAX_AUDIO_BYTES - size()) {
                fail(
                        "ark audio too large",
                        Messages.get("error.application_core.media.provider.audio.official_audio_transport.4"));
            }
            if (wave != null) {
                wave.append(chunk);
            } else {
                audio.writeBytes(chunk);
            }
        }

        private void capture(ArkFrame frame) {
            JsonNode payload = frame.jsonPayload();
            if (payload == null) {
                return;
            }
            terminal = payload;
            long words = positiveOrZeroLong(payload.path("usage").path("text_words"));
            if (words >= 0) {
                usageCharacters = words;
            }
            long duration = positiveLong(payload.path("audio_info").path("duration"));
            if (duration <= 0) {
                duration = positiveLong(payload.path("duration"));
            }
            if (duration > 0) {
                durationMs = duration;
            }
        }

        private int size() {
            return wave == null ? audio.size() : wave.size();
        }

        private byte[] finish() {
            return wave == null ? audio.toByteArray() : wave.finish();
        }

        private JsonNode terminal() {
            return terminal;
        }

        private Long usageCharacters() {
            return usageCharacters;
        }

        private Long durationMs() {
            return durationMs;
        }
    }

    private static final class ExplicitUpstreamFailure extends RuntimeException {
        private final String audit;

        private ExplicitUpstreamFailure(String audit) {
            super("explicit upstream failure", null, false, false);
            this.audit = audit;
        }

        private String audit() {
            return audit;
        }
    }
}
