package cn.tolim.righthand.application.core.tokendance.provider.audio;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.AudioProviderClient;
import cn.tolim.righthand.application.core.media.provider.ModelCodeResolver;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.util.AudioDurationProber;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceHttpResponse;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceResponseMapper;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceTransport;
import cn.tolim.righthand.application.core.voice.service.VoiceReferenceSampleService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TokenDanceAudioProviderClient implements AudioProviderClient {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String ARK = "tokendance:ark:tts";
    private static final int MAX_SSE_BYTES = 96 * 1024 * 1024;
    private final TokenDanceTransport transport;
    private final VoiceReferenceSampleService referenceSamples;
    private final TokenDanceAudioRecoveryStore recoveryStore;

    @Override
    public String protocol() {
        return ARK;
    }

    @Override
    public boolean supportsProtocol(String protocol) {
        return Set.of(ARK, "tokendance:ark:tts_ws", "tokendance:openai:chat-completions")
                .contains(protocol == null ? "" : protocol);
    }

    @Override
    public boolean supportsProviderCode(String code) {
        return "tokendance".equalsIgnoreCase(code == null ? "" : code.trim());
    }

    @Override
    public boolean supportsModel(String name) {
        return false;
    }

    @Override
    public ProviderSubmitResult submit(AiModelConfigVo config, MediaAudioGenerateRequest request) {
        TokenDanceAudioPayloads.validate(config, request);
        if (request.isPreviewMode())
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.1"));
        try {
            if ("tokendance:ark:tts_ws".equals(config.getProtocol())) {
                return TokenDanceWebSocketAudioSupport.submit(config, request, recoveryStore);
            }
            if ("tokendance:openai:chat-completions".equals(config.getProtocol())) {
                VoiceReferenceSampleService.Sample sample = VoiceReferenceSampleService.isReferenceModel(config)
                        ? referenceSamples.forSubmission(request)
                        : null;
                return TokenDanceMimoAudioSupport.submit(
                        config,
                        request,
                        sample == null ? null : sample.bytes(),
                        sample == null ? null : sample.mime(),
                        transport,
                        recoveryStore);
            }
            if (ARK.equals(config.getProtocol()))
                return recoveryStore.recoverOrGenerate(config, request, null, () -> ark(config, request));
            throw new ServiceException(Messages.get(
                    "error.application_core.tokendance.provider.audio.token_dance_audio_provider_client.1"));
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ServiceException(Messages.get(
                    "error.application_core.tokendance.provider.audio.token_dance_audio_provider_client.2"));
        }
    }

    private TokenDanceAudioRecoveryStore.GenerationResult ark(AiModelConfigVo config, MediaAudioGenerateRequest request)
            throws Exception {
        AtomicReference<TokenDanceAudioPayloads.DecodedAudio> decoded = new AtomicReference<>();
        TokenDanceHttpResponse response = transport.exchangeStream(
                "POST",
                config,
                cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceEndpoints.submitPath(
                        config, "/gateway/ark/v3/tts/unidirectional"),
                MAPPER.writeValueAsBytes(TokenDanceAudioPayloads.ark(config, request)),
                Map.of(
                        "X-Api-Resource-Id",
                        ModelCodeResolver.resolveUpstreamModel(config, request.getModelName()),
                        "X-Control-Require-Usage-Tokens-Return",
                        "*"),
                (stream, status, contentType, recovery) -> {
                    byte[] bytes = stream.readNBytes(MAX_SSE_BYTES + 1);
                    if (bytes.length > MAX_SSE_BYTES)
                        throw new ServiceException(
                                Messages.get("error.application_core.media.provider.audio.official_audio_transport.4"));
                    decoded.set(TokenDanceAudioPayloads.decodeArkSse(new String(bytes, StandardCharsets.UTF_8)));
                });
        if (!response.isSuccessful()) {
            if (TokenDanceAudioRecoveryStore.isDefinitiveHttpRejection(response)) {
                return TokenDanceAudioRecoveryStore.GenerationResult.failure(failure(response));
            }
            throw new ServiceException(Messages.get(
                    "error.application_core.tokendance.provider.audio.token_dance_audio_provider_client.3"));
        }
        TokenDanceAudioPayloads.DecodedAudio audio = decoded.get();
        if (audio == null)
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.10"));
        String format = StrUtil.blankToDefault(request.getAudioFormat(), "mp3");
        Integer durationMs = AudioDurationProber.probeDurationMs(audio.bytes());
        Map<String, Object> usage = new java.util.LinkedHashMap<>();
        JsonNode words = audio.terminal().path("usage").path("text_words");
        if (words.isIntegralNumber() && words.longValue() >= 0) usage.put("usage_characters", words.longValue());
        return TokenDanceAudioRecoveryStore.GenerationResult.success(new TokenDanceAudioRecoveryStore.GeneratedAudio(
                audio.bytes(),
                format,
                durationMs == null ? null : durationMs.longValue(),
                usage,
                audio.terminal().toString(),
                null));
    }

    private ProviderSubmitResult failure(TokenDanceHttpResponse response) {
        return ProviderSubmitResult.builder()
                .rawResponse(TokenDanceResponseMapper.auditBody(response))
                .build();
    }

    @Override
    public ProviderTaskResult query(AiModelConfigVo config, String taskId) {
        return ProviderTaskResult.builder()
                .status("PROCESSING")
                .querySuccessful(false)
                .terminalConfirmed(false)
                .errorMessage(Messages.get(
                        "error.application_core.tokendance.provider.audio.token_dance_audio_provider_client.4"))
                .build();
    }
}
