package cn.tolim.righthand.application.core.tokendance.provider.video;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.ReferencePromptSanitizer;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceEndpoints;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDancePayloadSupport;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceProtocols;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class TokenDanceKlingOmniVideoStrategy implements TokenDanceVideoProtocolStrategy {
    private static final Pattern IMAGE_REFERENCE = Pattern.compile("图片(\\d+)(?:\\[[^]]*])?");
    private static final Pattern CONTENT_REFERENCE = Pattern.compile("@([A-Za-z][A-Za-z0-9_-]{0,63})");
    private static final Pattern ELEMENT_ID = Pattern.compile("[A-Za-z0-9_-]{1,128}");
    private static final Set<String> AUDIO_MODES = Set.of("off", "native", "original");
    private static final Set<String> RESOLUTIONS = Set.of("720p", "1080p", "4k");
    private static final Set<String> ASPECT_RATIOS = Set.of("16:9", "9:16", "1:1");
    private static final Set<String> SCENES =
            Set.of("omni_t2v", "omni_i2v", "omni_first_last", "omni_reference", "omni_feature_video", "omni_edit");

    @Override
    public String protocol() {
        return TokenDanceProtocols.KLING_OMNI_VIDEO;
    }

    @Override
    public String submitPath() {
        return TokenDanceEndpoints.KLING_OMNI_SUBMIT;
    }

    @Override
    public String queryTemplate() {
        return TokenDanceEndpoints.KLING_OMNI_QUERY;
    }

    @Override
    public TokenDanceVideoResponseMapper.Shape responseShape() {
        return TokenDanceVideoResponseMapper.Shape.KLING;
    }

    @Override
    public void sanitizePrompt(MediaVideoGenerateRequest request, TokenDanceVideoInputs inputs) {
        int images = inputs.referenceImages.size()
                + (inputs.firstFrame == null ? 0 : 1)
                + (inputs.lastFrame == null ? 0 : 1);
        ReferencePromptSanitizer.sanitizeInPlacePreservingSubjectRefs(request, images, 0);
    }

    @Override
    public Map<String, Object> buildBody(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        TokenDanceVideoInputs.rejectUnknownRequestOptions(
                modelConfig,
                request,
                Set.of(
                        "elements",
                        "klingScenario",
                        "videoScenario",
                        "operation",
                        "audioMode",
                        "multi_shot",
                        "multiShot"));
        TokenDanceVideoInputs inputs = TokenDanceVideoInputs.from(modelConfig, request);
        TokenDanceVideoBodySupport.require(
                StrUtil.isNotBlank(inputs.prompt),
                Messages.get(
                        "error.application_core.tokendance.provider.video.token_dance_happy_horse_video_strategy.2"));
        TokenDanceVideoBodySupport.reject(
                !inputs.referenceAudios.isEmpty(),
                Messages.get(
                        "error.application_core.tokendance.provider.video.token_dance_kling_image_video_strategy.2"));
        List<ElementInput> elements = readElements(inputs.options.get("elements"));
        String scene = resolveScene(modelConfig, inputs, elements);
        validateSceneInputs(scene, inputs, elements);
        boolean edit = "omni_edit".equals(scene);
        boolean hasVideo = !inputs.referenceVideos.isEmpty();

        List<Map<String, Object>> contents = new ArrayList<>();
        List<String> imageIds = new ArrayList<>();
        int imageIndex = 1;
        if (StrUtil.isNotBlank(inputs.firstFrame)) {
            String id = "image_" + imageIndex++;
            contents.add(TokenDanceVideoBodySupport.content("first_frame", null, inputs.firstFrame, null, id));
            imageIds.add(id);
        }
        if (StrUtil.isNotBlank(inputs.lastFrame)) {
            String id = "image_" + imageIndex++;
            contents.add(TokenDanceVideoBodySupport.content("last_frame", null, inputs.lastFrame, null, id));
            imageIds.add(id);
        }
        for (String url : inputs.referenceImages) {
            String id = "image_" + imageIndex++;
            contents.add(TokenDanceVideoBodySupport.content("refer_image", null, url, null, id));
            imageIds.add(id);
        }
        int videoIndex = 1;
        for (String url : inputs.referenceVideos) {
            String id = "video_" + videoIndex++;
            contents.add(
                    TokenDanceVideoBodySupport.content(edit ? "base_video" : "feature_video", null, url, null, id));
        }
        int elementIndex = 1;
        Set<String> contentIds = new java.util.LinkedHashSet<>(imageIds);
        if (hasVideo) {
            contentIds.add("video_1");
        }
        for (ElementInput element : elements) {
            String id = StrUtil.blankToDefault(element.referenceId(), "element_" + elementIndex++);
            TokenDanceVideoBodySupport.require(
                    contentIds.add(id),
                    Messages.get("error.application_core.media.provider.kling_video_request_builder.2"));
            Map<String, Object> content = new LinkedHashMap<>();
            content.put("type", "element");
            content.put("element_id", element.elementId());
            content.put("id", id);
            contents.add(content);
        }
        contents.add(
                0,
                TokenDanceVideoBodySupport.content(
                        "prompt",
                        retainKnownReferences(rehydratePrompt(inputs.prompt, imageIds), contentIds),
                        null,
                        null,
                        null));

        Map<String, Object> settings = new LinkedHashMap<>();
        String resolution = TokenDanceVideoBodySupport.lowerResolution(inputs.resolution);
        if (resolution != null) {
            TokenDanceVideoBodySupport.require(
                    RESOLUTIONS.contains(resolution),
                    Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.7"));
            settings.put("resolution", resolution);
        }
        if (!edit) {
            if (inputs.duration != null) {
                TokenDanceVideoBodySupport.require(
                        inputs.duration >= 3 && inputs.duration <= 15,
                        Messages.get("error.application_core.storyboard.support.storyboard_duration_resolver.2"));
            }
            TokenDanceVideoBodySupport.putIfPresent(settings, "duration", inputs.duration);
        }
        if (hasVideo && StrUtil.isNotBlank(inputs.ratio)) {
            throw new cn.tolim.righthand.support.exception.ServiceException(Messages.get(
                    "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.1"));
        }
        if (StrUtil.isNotBlank(inputs.ratio)) {
            TokenDanceVideoBodySupport.require(
                    ASPECT_RATIOS.contains(inputs.ratio.trim()),
                    Messages.get("error.application_core.media.service.video_input_aspect_ratio_normalizer.2"));
            settings.put("aspect_ratio", inputs.ratio.trim());
        }
        String audioMode = audioMode(inputs, edit);
        settings.put("audio", audioMode);
        Boolean multiShot = TokenDancePayloadSupport.bool(inputs.options, "multi_shot", "multiShot");
        if ("omni_feature_video".equals(scene)) {
            TokenDanceVideoBodySupport.reject(
                    !"off".equals(audioMode),
                    Messages.get(
                            "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.3"));
            TokenDanceVideoBodySupport.reject(
                    Boolean.FALSE.equals(multiShot),
                    Messages.get(
                            "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.4"));
            settings.put("multi_shot", true);
        } else if (edit) {
            TokenDanceVideoBodySupport.reject(
                    Boolean.TRUE.equals(multiShot),
                    Messages.get(
                            "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.5"));
            settings.put("multi_shot", false);
        } else if (multiShot != null) {
            settings.put("multi_shot", multiShot);
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model_name", inputs.model);
        body.put("contents", contents);
        body.put("settings", settings);
        Map<String, Object> options = TokenDanceVideoBodySupport.watermarkOptions(inputs);
        if (!options.isEmpty()) {
            body.put("options", options);
        }
        return body;
    }

    private String audioMode(TokenDanceVideoInputs inputs, boolean edit) {
        String configured = TokenDancePayloadSupport.text(inputs.options, "audioMode");
        if (StrUtil.isBlank(configured)) {
            configured = Boolean.TRUE.equals(inputs.generateAudio) ? "native" : "off";
        }
        String normalized = configured.trim().toLowerCase(Locale.ROOT);
        TokenDanceVideoBodySupport.require(
                AUDIO_MODES.contains(normalized),
                Messages.get(
                        "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.6"));
        TokenDanceVideoBodySupport.reject(
                !edit && "original".equals(normalized),
                Messages.get(
                        "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.6"));
        return normalized;
    }

    private String resolveScene(
            AiModelConfigVo modelConfig, TokenDanceVideoInputs inputs, List<ElementInput> elements) {
        String configured =
                TokenDancePayloadSupport.text(inputs.options, "klingScenario", "videoScenario", "operation");
        if (StrUtil.isNotBlank(configured)) {
            String normalized = configured.trim().toLowerCase(Locale.ROOT).replace('-', '_');
            if ("edit".equals(normalized)) normalized = "omni_edit";
            TokenDanceVideoBodySupport.require(
                    SCENES.contains(normalized),
                    Messages.get(
                            "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.7"));
            return normalized;
        }
        if (inputs.videoEditMode(modelConfig)) return "omni_edit";
        if (!inputs.referenceVideos.isEmpty()) return "omni_feature_video";
        if (StrUtil.isNotBlank(inputs.firstFrame) && StrUtil.isNotBlank(inputs.lastFrame)) {
            return "omni_first_last";
        }
        if (!inputs.referenceImages.isEmpty() || !elements.isEmpty()) return "omni_reference";
        if (StrUtil.isNotBlank(inputs.firstFrame)) return "omni_i2v";
        return "omni_t2v";
    }

    private void validateSceneInputs(String scene, TokenDanceVideoInputs inputs, List<ElementInput> elements) {
        boolean first = StrUtil.isNotBlank(inputs.firstFrame);
        boolean last = StrUtil.isNotBlank(inputs.lastFrame);
        int references = inputs.referenceImages.size();
        int videos = inputs.referenceVideos.size();
        TokenDanceVideoBodySupport.reject(
                videos > 1,
                Messages.get(
                        "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.8"));
        switch (scene) {
            case "omni_t2v" ->
                TokenDanceVideoBodySupport.reject(
                        first || last || references > 0 || videos > 0 || !elements.isEmpty(),
                        Messages.get(
                                "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.9"));
            case "omni_i2v" -> {
                TokenDanceVideoBodySupport.require(
                        first,
                        Messages.get(
                                "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.10"));
                TokenDanceVideoBodySupport.reject(
                        last || references > 0 || videos > 0 || !elements.isEmpty(),
                        Messages.get(
                                "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.11"));
            }
            case "omni_first_last" -> {
                TokenDanceVideoBodySupport.require(
                        first && last,
                        Messages.get(
                                "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.12"));
                TokenDanceVideoBodySupport.reject(
                        references > 0 || videos > 0,
                        Messages.get(
                                "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.13"));
                TokenDanceVideoBodySupport.reject(
                        elements.size() > 3,
                        Messages.get(
                                "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.14"));
            }
            case "omni_reference" -> {
                TokenDanceVideoBodySupport.require(
                        references > 0 || first || !elements.isEmpty(),
                        Messages.get(
                                "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.15"));
                TokenDanceVideoBodySupport.reject(
                        videos > 0,
                        Messages.get(
                                "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.16"));
                validateReferenceCombination(references + (first ? 1 : 0) + (last ? 1 : 0), elements);
            }
            case "omni_feature_video", "omni_edit" -> {
                TokenDanceVideoBodySupport.require(
                        videos == 1,
                        Messages.get(
                                "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.17"));
                TokenDanceVideoBodySupport.reject(
                        first || last,
                        Messages.get(
                                "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.18"));
                validateVideoCombination(references, elements);
            }
            default ->
                throw new IllegalStateException(Messages.get(
                        "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.2"));
        }
    }

    private void validateReferenceCombination(int imageCount, List<ElementInput> elements) {
        int videoCharacters = countElementType(elements, "video_character_elements");
        int multiImageElements = countElementType(elements, "multi_image_elements");
        TokenDanceVideoBodySupport.reject(
                videoCharacters > 3,
                Messages.get(
                        "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.19"));
        int maxImages = videoCharacters > 0 && (multiImageElements > 0 || imageCount > 0) ? 4 : 7;
        TokenDanceVideoBodySupport.reject(
                imageCount + multiImageElements > maxImages,
                Messages.get(
                        "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.20"));
    }

    private void validateVideoCombination(int imageCount, List<ElementInput> elements) {
        int videoCharacters = countElementType(elements, "video_character_elements");
        int multiImageElements = countElementType(elements, "multi_image_elements");
        TokenDanceVideoBodySupport.reject(
                videoCharacters > 0 && multiImageElements > 0,
                Messages.get(
                        "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.21"));
        TokenDanceVideoBodySupport.reject(
                videoCharacters > 0 && imageCount > 0,
                Messages.get(
                        "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.22"));
        TokenDanceVideoBodySupport.reject(
                videoCharacters > 1,
                Messages.get(
                        "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.23"));
        if (videoCharacters == 0) {
            TokenDanceVideoBodySupport.reject(
                    imageCount + multiImageElements > 4,
                    Messages.get(
                            "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.24"));
        }
    }

    private int countElementType(List<ElementInput> elements, String expected) {
        int count = 0;
        for (ElementInput element : elements) {
            TokenDanceVideoBodySupport.require(
                    Set.of("video_character_elements", "multi_image_elements").contains(element.elementType()),
                    Messages.get(
                            "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.25"));
            if (expected.equals(element.elementType())) count++;
        }
        return count;
    }

    private List<ElementInput> readElements(Object raw) {
        if (raw == null) return List.of();
        TokenDanceVideoBodySupport.require(
                raw instanceof Iterable<?>,
                Messages.get(
                        "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.26"));
        List<ElementInput> result = new ArrayList<>();
        Set<String> ids = new java.util.LinkedHashSet<>();
        for (Object item : (Iterable<?>) raw) {
            TokenDanceVideoBodySupport.require(
                    item instanceof Map<?, ?>,
                    Messages.get(
                            "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.27"));
            Map<?, ?> map = (Map<?, ?>) item;
            String elementId = text(map, "element_id", "elementId");
            String referenceId = text(map, "id");
            String elementType = text(map, "element_type", "elementType");
            TokenDanceVideoBodySupport.require(
                    elementId != null && ELEMENT_ID.matcher(elementId).matches(),
                    Messages.get(
                            "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.28"));
            if (referenceId != null) {
                TokenDanceVideoBodySupport.require(
                        CONTENT_REFERENCE.matcher("@" + referenceId).matches(),
                        Messages.get(
                                "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.29"));
                TokenDanceVideoBodySupport.require(
                        ids.add(referenceId),
                        Messages.get("error.application_core.media.provider.kling_video_request_builder.2"));
            }
            TokenDanceVideoBodySupport.require(
                    elementType != null,
                    Messages.get(
                            "error.application_core.tokendance.provider.video.token_dance_kling_omni_video_strategy.30"));
            result.add(new ElementInput(elementId, referenceId, elementType.toLowerCase(Locale.ROOT)));
        }
        return List.copyOf(result);
    }

    private String text(Map<?, ?> map, String... keys) {
        for (String key : keys) {
            Object value = map.get(key);
            if (value != null && StrUtil.isNotBlank(String.valueOf(value)))
                return String.valueOf(value).trim();
        }
        return null;
    }

    private String rehydratePrompt(String prompt, List<String> imageIds) {
        if (imageIds.isEmpty()) {
            return prompt;
        }
        Matcher matcher = IMAGE_REFERENCE.matcher(prompt);
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            int index = Integer.parseInt(matcher.group(1));
            String replacement =
                    index > 0 && index <= imageIds.size() ? "@" + imageIds.get(index - 1) : matcher.group();
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private String retainKnownReferences(String prompt, Set<String> contentIds) {
        Matcher matcher = CONTENT_REFERENCE.matcher(prompt);
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            String id = matcher.group(1);
            matcher.appendReplacement(result, Matcher.quoteReplacement(contentIds.contains(id) ? matcher.group() : id));
        }
        matcher.appendTail(result);
        TokenDanceVideoBodySupport.require(
                result.length() <= 3072,
                Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.10"));
        return result.toString();
    }

    private record ElementInput(String elementId, String referenceId, String elementType) {}
}
