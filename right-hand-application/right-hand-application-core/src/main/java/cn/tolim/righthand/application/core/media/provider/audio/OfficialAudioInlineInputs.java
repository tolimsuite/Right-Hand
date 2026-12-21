package cn.tolim.righthand.application.core.media.provider.audio;

import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.service.VerifiedMediaMetadataService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class OfficialAudioInlineInputs {
    private static final String PREFIX = "@right-hand-audio-blob:";
    private final OfficialAudioArtifacts artifacts;
    private final VerifiedMediaMetadataService metadata;

    public void stage(MediaAudioGenerateRequest request) {
        Map<String, String> references = request.getStagedAudioInputs() == null
                ? new LinkedHashMap<>()
                : new LinkedHashMap<>(request.getStagedAudioInputs());
        walk(request.getOptions(), (map, key, value) -> {
            if (value.startsWith(PREFIX)) {
                if (!references.containsKey(value))
                    throw new ServiceException(
                            Messages.get("error.application_core.media.provider.audio.official_audio_inline_inputs.1"));
                return;
            }
            if (value.length() > 34952536)
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.audio.official_audio_inline_inputs.2"));
            byte[] bytes;
            try {
                bytes = Base64.getDecoder().decode(value);
            } catch (Exception invalid) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.audio.official_audio_inline_inputs.3"));
            }
            if (bytes.length == 0 || bytes.length > 25 * 1024 * 1024)
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.audio.official_audio_inline_inputs.2"));
            String mime = String.valueOf(map.get("mime_type"));
            String format = switch (mime) {
                case "audio/mpeg" -> "mp3";
                case "audio/wav" -> "wav";
                default ->
                    throw new ServiceException(
                            Messages.get("error.application_core.media.provider.audio.official_audio_inline_inputs.4"));
            };
            String marker = PREFIX + cn.hutool.crypto.SecureUtil.sha256().digestHex(bytes);
            if (!references.containsKey(marker))
                references.put(
                        marker,
                        artifacts.store(bytes, format, "reference", 0, Map.of()).getUrl());
            map.put(key, marker);
        });
        request.setStagedAudioInputs(references);
    }

    public void materialize(Map<String, Object> body, MediaAudioGenerateRequest request) {
        walk(body, (map, key, value) -> {
            if (!value.startsWith(PREFIX) || request.getStagedAudioInputs() == null)
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.audio.official_audio_inline_inputs.5"));
            String source = request.getStagedAudioInputs().get(value);
            if (source == null)
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.audio.official_audio_inline_inputs.6"));
            map.put(key, Base64.getEncoder().encodeToString(metadata.readTrustedBytes(source, 25 * 1024 * 1024)));
        });
    }

    @SuppressWarnings("unchecked")
    private static void walk(Object value, Handler handler) {
        if (value instanceof Map<?, ?> raw) {
            Map<String, Object> map = (Map<String, Object>) raw;
            for (String key : new ArrayList<>(map.keySet())) {
                Object child = map.get(key);
                if (key.equals("content_base64") && child instanceof String text) handler.accept(map, key, text);
                else walk(child, handler);
            }
        } else if (value instanceof List<?> list) for (Object child : list) walk(child, handler);
    }

    private interface Handler {
        void accept(Map<String, Object> map, String key, String value);
    }
}
