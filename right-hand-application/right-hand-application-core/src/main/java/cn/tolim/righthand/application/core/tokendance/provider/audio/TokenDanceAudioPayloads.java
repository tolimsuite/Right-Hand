package cn.tolim.righthand.application.core.tokendance.provider.audio;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.util.WaveAudioAssembler;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDancePayloadSupport;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public final class TokenDanceAudioPayloads {
    private static final Set<String> ARK_FORMATS = Set.of("mp3", "wav", "pcm", "ogg_opus");
    private static final int MAX_AUDIO_BYTES = 64 * 1024 * 1024;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private TokenDanceAudioPayloads() {}

    public static void validate(AiModelConfigVo config, MediaAudioGenerateRequest request) {
        if (!"tokendance".equalsIgnoreCase(config.getProviderCode())) return;
        String protocol = config.getProtocol();
        if (request.isPreviewMode())
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.1"));
        if ("tokendance:openai:chat-completions".equals(protocol)) {
            TokenDanceMimoAudioSupport.validate(config, request);
            return;
        }
        if ("tokendance:ark:tts_ws".equals(protocol)) {
            TokenDanceWebSocketAudioSupport.validate(config, request);
            return;
        }
        if (!"tokendance:ark:tts".equals(protocol))
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.2"));
        String format = StrUtil.blankToDefault(request.getAudioFormat(), "mp3");
        if (!ARK_FORMATS.contains(format))
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.3"));
        if (StrUtil.isBlank(request.getTtsText()) || StrUtil.isBlank(request.getVoiceCode()))
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.4"));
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
        if (StrUtil.isNotBlank(request.getEmotion())) {
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.5"));
        }
        if (request.getEmotionScale() != null)
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.5"));
        if (request.getSampleRate() != null
                && !Set.of(8000, 16000, 22050, 24000, 32000, 44100, 48000).contains(request.getSampleRate())) {
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.6"));
        }
        if (Boolean.TRUE.equals(request.getEnableTimestamp()))
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.7"));
        Map<String, Object> options = request.getOptions();
        if (options != null) {
            TokenDancePayloadSupport.rejectUnknownRequestOptions(config, options, Set.of("silenceDurationMs"));
            if (options.get("silenceDurationMs") != null) {
                try {
                    range(
                            Integer.valueOf(String.valueOf(options.get("silenceDurationMs"))),
                            0,
                            30000,
                            Messages.get(
                                    "error.application_core.tokendance.provider.audio.token_dance_audio_payloads.8"));
                } catch (NumberFormatException ex) {
                    throw new ServiceException(Messages.get(
                            "error.application_core.tokendance.provider.audio.token_dance_audio_payloads.8"));
                }
            }
        }
    }

    public static Map<String, Object> ark(AiModelConfigVo config, MediaAudioGenerateRequest request) {
        validate(config, request);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("text", request.getTtsText());
        params.put("speaker", request.getVoiceCode());
        Map<String, Object> audio = new LinkedHashMap<>();
        audio.put("format", StrUtil.blankToDefault(request.getAudioFormat(), "mp3"));
        audio.put("sample_rate", request.getSampleRate() == null ? 24000 : request.getSampleRate());
        if (request.getSpeechRate() != null) audio.put("speech_rate", request.getSpeechRate());
        if (request.getLoudnessRate() != null) audio.put("loudness_rate", request.getLoudnessRate());
        params.put("audio_params", audio);
        Map<String, Object> additions = new LinkedHashMap<>();
        if (request.getPitch() != null) additions.put("post_process", Map.of("pitch", request.getPitch()));
        if (request.getOptions() != null && request.getOptions().get("silenceDurationMs") != null) {
            try {
                int silence =
                        Integer.parseInt(String.valueOf(request.getOptions().get("silenceDurationMs")));
                range(
                        silence,
                        0,
                        30000,
                        Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.8"));
                additions.put("silence_duration", silence);
            } catch (NumberFormatException ex) {
                throw new ServiceException(
                        Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.8"));
            }
        }
        if (!additions.isEmpty()) params.put("additions", stringify(additions));
        return cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody.apply(
                config, Map.of("req_params", params), request);
    }

    public static DecodedAudio decodeArkSse(String response) {
        WaveAudioAssembler audio = new WaveAudioAssembler();
        boolean completed = false;
        JsonNode terminal = MAPPER.createObjectNode();
        try {
            StringBuilder event = new StringBuilder();
            String normalized = response == null ? "" : response.replace("\r\n", "\n");
            for (String line : (normalized + "\n\n").split("\n", -1)) {
                if (line.startsWith("data:")) {
                    if (!event.isEmpty()) event.append('\n');
                    event.append(line.substring(5).stripLeading());
                } else if (line.isEmpty() && !event.isEmpty()) {
                    JsonNode frame = MAPPER.readTree(event.toString());
                    event.setLength(0);
                    int code = frame.path("code").asInt(-1);
                    if (code == 20000000) {
                        completed = true;
                        terminal = frame;
                        break;
                    }
                    if (code != 0)
                        throw new ServiceException(Messages.get(
                                "error.application_core.tokendance.provider.audio.token_dance_audio_payloads.9"));
                    String encoded = frame.path("data").asText();
                    if (!encoded.isEmpty()) {
                        if (encoded.length() > MAX_AUDIO_BYTES * 2L)
                            throw new ServiceException(Messages.get(
                                    "error.application_core.media.provider.audio.official_audio_transport.4"));
                        byte[] chunk = Base64.getDecoder().decode(encoded);
                        if (audio.size() + (long) chunk.length > MAX_AUDIO_BYTES)
                            throw new ServiceException(Messages.get(
                                    "error.application_core.media.provider.audio.official_audio_transport.4"));
                        audio.append(chunk);
                    }
                }
            }
            if (!completed || audio.size() == 0)
                throw new ServiceException(
                        Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.10"));
            return new DecodedAudio(audio.finish(), terminal);
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.11"));
        }
    }

    public record DecodedAudio(byte[] bytes, JsonNode terminal) {
        @Override
        public String toString() {
            return "DecodedAudio[bytes=" + bytes.length + "]";
        }
    }

    private static void range(Integer value, int min, int max, String message) {
        if (value != null && (value < min || value > max)) throw new ServiceException(message);
    }

    private static String stringify(Object object) {
        try {
            return MAPPER.writeValueAsString(object);
        } catch (Exception ex) {
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.12"));
        }
    }
}
