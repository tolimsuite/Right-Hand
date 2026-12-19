package cn.tolim.righthand.application.core.media.service;

import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.ReferenceAudioInput;
import cn.tolim.righthand.application.core.media.dto.ReferenceVideoInput;
import cn.tolim.righthand.communal.integration.oss.core.OssTemplate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ModelResourceUrlSigner {
    private static final Set<String> TEXT_MEDIA_TYPES = Set.of("image", "audio", "video", "document");

    private final OssTemplate ossTemplate;

    public void sign(MediaImageGenerateRequest request) {
        if (request == null) {
            return;
        }
        request.setReferenceImageUrl(signOne(request.getReferenceImageUrl()));
        request.setMaskImageUrl(signOne(request.getMaskImageUrl()));
        request.setOptions(signMap(request.getOptions()));
    }

    public void sign(MediaVideoGenerateRequest request) {
        if (request == null) {
            return;
        }
        Map<String, String> signedUrls = new LinkedHashMap<>();
        request.setImageUrl(signOne(request.getImageUrl(), signedUrls));
        if (request.getReferenceAudios() != null) {
            for (ReferenceAudioInput audio : request.getReferenceAudios()) {
                if (audio != null) {
                    audio.setSampleUrl(signOne(audio.getSampleUrl(), signedUrls));
                }
            }
        }
        if (request.getResolvedReferenceVideos() != null) {
            List<ReferenceVideoInput> videos = new ArrayList<>();
            for (ReferenceVideoInput video : request.getResolvedReferenceVideos()) {
                if (video == null) {
                    videos.add(null);
                    continue;
                }
                videos.add(new ReferenceVideoInput(
                        video.getRecordId(),
                        signOne(video.getVideoUrl(), signedUrls),
                        video.getDurationMs(),
                        video.getFileSizeBytes(),
                        video.getWidth(),
                        video.getHeight(),
                        video.getFps(),
                        video.getFormat()));
            }
            request.setResolvedReferenceVideos(videos);
        }
        request.setOptions(signMap(request.getOptions(), signedUrls));
    }

    public void sign(MediaTextGenerateRequest request) {
        if (request == null || request.getMessages() == null) {
            return;
        }
        Map<String, String> signedUrls = new LinkedHashMap<>();
        for (MediaTextGenerateRequest.TextMessageItem message : request.getMessages()) {
            if (message == null || message.getParts() == null) {
                continue;
            }
            for (MediaTextGenerateRequest.TextContentPart part : message.getParts()) {
                if (part != null
                        && part.getType() != null
                        && TEXT_MEDIA_TYPES.contains(part.getType().toLowerCase(java.util.Locale.ROOT))) {
                    part.setUrl(signOne(part.getUrl(), signedUrls));
                }
            }
        }
    }

    public void sign(MediaAudioGenerateRequest request) {
        if (request != null) {
            request.setOptions(signMap(request.getOptions()));
        }
    }

    private String signOne(String value) {
        return ossTemplate.isManagedResourceUrl(value) ? ossTemplate.getModelSignedUrl(value) : value;
    }

    public String signImageUrl(String value) {
        return signOne(value);
    }

    private Map<String, Object> signMap(Map<String, Object> source) {
        return signMap(source, new LinkedHashMap<>());
    }

    private String signOne(String value, Map<String, String> signedUrls) {
        return value == null ? null : signedUrls.computeIfAbsent(value, this::signOne);
    }

    private Map<String, Object> signMap(Map<String, Object> source, Map<String, String> signedUrls) {
        if (source == null || source.isEmpty()) {
            return source;
        }
        Map<String, Object> result = new LinkedHashMap<>(source.size());
        source.forEach((key, value) -> result.put(key, signValue(key, value, signedUrls)));
        return result;
    }

    private Object signValue(String fieldName, Object value, Map<String, String> signedUrls) {
        if (value instanceof String text) {
            return isResourceField(fieldName) ? signOne(text, signedUrls) : text;
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> result = new LinkedHashMap<>();
            map.forEach((key, item) -> {
                String nestedName = String.valueOf(key);
                result.put(nestedName, signValue(nestedName, item, signedUrls));
            });
            return result;
        }
        if (value instanceof List<?> list) {
            List<Object> result = new ArrayList<>(list.size());
            for (Object item : list) {
                result.add(signValue(fieldName, item, signedUrls));
            }
            return result;
        }
        return value;
    }

    private boolean isResourceField(String fieldName) {
        if (fieldName == null) {
            return false;
        }
        String name = fieldName.toLowerCase(java.util.Locale.ROOT);
        if (name.contains("callback")
                || name.contains("webhook")
                || name.contains("endpoint")
                || name.contains("baseurl")
                || name.contains("apiurl")) {
            return false;
        }
        return name.endsWith("url")
                || name.endsWith("urls")
                || name.contains("image")
                || name.contains("video")
                || name.contains("audio")
                || name.contains("reference")
                || name.contains("firstframe")
                || name.contains("lastframe");
    }
}
