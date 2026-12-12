package cn.tolim.righthand.plugin.cuckoo4j;

import cn.tolim.cuckoo4j.contract.capability.AudioCapability;
import cn.tolim.cuckoo4j.contract.capability.CostProfile;
import cn.tolim.cuckoo4j.contract.capability.DurationRange;
import cn.tolim.cuckoo4j.contract.capability.ModelCapabilities;
import cn.tolim.cuckoo4j.contract.error.ProviderException;
import cn.tolim.cuckoo4j.contract.generation.AudioGenerationRequest;
import cn.tolim.cuckoo4j.contract.generation.AudioGenerationResult;
import cn.tolim.cuckoo4j.contract.generation.ProviderFailure;
import cn.tolim.cuckoo4j.contract.provider.AudioProvider;
import cn.tolim.cuckoo4j.core.Cuckoo4j;
import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.channel.Channel;
import cn.tolim.righthand.domain.channel.ChannelModel;
import cn.tolim.righthand.domain.channel.ChannelRequest;
import cn.tolim.righthand.domain.channel.ChannelResponse;
import cn.tolim.righthand.domain.channel.GenerationArtifact;
import cn.tolim.righthand.plugin.ChannelGatewayRouter;
import cn.tolim.righthand.plugin.PluginErrorCode;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Cuckoo4jAudioGatewayTest {

    private static final String CHANNEL_NAME = "openai-tts";
    private static final String MODEL_ID = "tts-1";
    private static final String API_KEY = "test-speech-key";

    @TempDir
    Path workDirectory;

    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    private Channel audioChannel() {
        return new Channel(Id.generate(), CHANNEL_NAME, true,
                List.of(new ChannelModel(MODEL_ID, ChannelCapability.AUDIO)));
    }

    private ChannelGatewayRouter assembleRouter() {
        return Cuckoo4jAssembly.assemble(List.of(new MediaModelConfig(CHANNEL_NAME, MODEL_ID,
                        ChannelCapability.AUDIO, baseUrl(), API_KEY, null, Map.of())),
                Map.of(), workDirectory);
    }

    private void startServer(com.sun.net.httpserver.HttpHandler handler) throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/v1/audio/speech", handler);
        server.start();
    }

    private String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
    }

    @Test
    void synthesizesSpeechAndReturnsTheRegisteredAudioArtifact() throws IOException {
        byte[] audio = "ID3-fake-speech-bytes".getBytes(StandardCharsets.US_ASCII);
        AtomicReference<String> requestBody = new AtomicReference<>();
        AtomicReference<String> authorization = new AtomicReference<>();
        startServer(exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            exchange.getResponseHeaders().add("Content-Type", "audio/mpeg");
            exchange.sendResponseHeaders(200, audio.length);
            try (OutputStream body = exchange.getResponseBody()) {
                body.write(audio);
            }
        });

        ChannelResponse response = assembleRouter().invoke(ChannelCapability.AUDIO, audioChannel(),
                new ChannelRequest(null, "hello there", Map.of("voice", "alloy")));

        GenerationArtifact artifact = response.artifacts().getFirst();
        assertEquals("audio/mpeg", artifact.mediaType());
        Path file = Path.of(URI.create(artifact.uri()));
        assertTrue(Files.exists(file));
        assertArrayEquals(audio, Files.readAllBytes(file));
        assertEquals(sha256Hex(audio), artifact.metadata().get("sha256"));
        assertEquals(audio.length, ((Number) artifact.metadata().get("sizeBytes")).intValue());
        JsonNode payload = new ObjectMapper().readTree(requestBody.get());
        assertEquals(MODEL_ID, payload.get("model").asText());
        assertEquals("hello there", payload.get("input").asText());
        assertEquals("alloy", payload.get("voice").asText());
        assertEquals("mp3", payload.get("response_format").asText());
        assertEquals(1.0, payload.get("speed").asDouble());
        assertEquals("Bearer " + API_KEY, authorization.get());
        assertEquals("USD", response.cost().baseline().currency().getCurrencyCode());
    }

    @Test
    void rejectsProviderErrorStatusAsProviderFailed() throws IOException {
        startServer(exchange -> {
            byte[] body = "{\"error\":{\"message\":\"invalid voice\"}}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(400, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });

        BizException exception = assertThrows(BizException.class,
                () -> assembleRouter().invoke(ChannelCapability.AUDIO, audioChannel(),
                        new ChannelRequest(null, "hello", Map.of("voice", "alloy"))));

        assertEquals(PluginErrorCode.PROVIDER_FAILED, exception.errorCode());
        ProviderException cause = (ProviderException) exception.getCause();
        assertEquals(ProviderFailure.Category.INVALID_REQUEST, cause.failure().category());
        assertFalse(exception.getMessage().contains(API_KEY));
    }

    @Test
    void mapsProviderTimeoutToProviderFailed() {
        Cuckoo4jChannelGateway gateway = new Cuckoo4jChannelGateway(Cuckoo4j.builder()
                .provider(new TimedOutAudioProvider())
                .build());
        Channel channel = new Channel(Id.generate(), "timeout", true,
                List.of(new ChannelModel("tts-timeout", ChannelCapability.AUDIO)));

        BizException exception = assertThrows(BizException.class,
                () -> gateway.invoke(ChannelCapability.AUDIO, channel,
                        new ChannelRequest(null, "hello", Map.of("voice", "alloy"))));

        assertEquals(PluginErrorCode.PROVIDER_FAILED, exception.errorCode());
        assertEquals(ProviderFailure.Category.TIMEOUT,
                ((ProviderException) exception.getCause()).failure().category());
    }

    @Test
    void rejectsAMissingVoiceWithoutCallingTheProvider() throws IOException {
        AtomicInteger requests = new AtomicInteger();
        startServer(exchange -> {
            requests.incrementAndGet();
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });

        BizException exception = assertThrows(BizException.class,
                () -> assembleRouter().invoke(ChannelCapability.AUDIO, audioChannel(),
                        ChannelRequest.of("hello")));

        assertEquals(PluginErrorCode.INVALID_OPTION, exception.errorCode());
        assertEquals(List.of("voice"), exception.arguments());
        assertEquals(0, requests.get());
    }

    private static String sha256Hex(byte[] value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static final class TimedOutAudioProvider implements AudioProvider {

        private static final AudioCapability CAPABILITY = AudioCapability.standard(
                DurationRange.ofSeconds(1, 300), Set.of(24000), 1, Set.of("mp3"),
                Set.of(AudioCapability.Feature.TEXT_TO_SPEECH), 4096);

        @Override
        public String providerId() {
            return "timeout";
        }

        @Override
        public String displayName() {
            return "Timeout";
        }

        @Override
        public List<ModelCapabilities> capabilities() {
            return List.of(ModelCapabilities.audio("timeout", "tts-timeout", CAPABILITY,
                    CostProfile.free("USD")));
        }

        @Override
        public AudioGenerationResult generate(AudioGenerationRequest request) {
            throw new ProviderException(ProviderFailure.timeout("Speech provider timed out"));
        }
    }
}
