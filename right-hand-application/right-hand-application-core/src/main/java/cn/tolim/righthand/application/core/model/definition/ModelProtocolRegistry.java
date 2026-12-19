package cn.tolim.righthand.application.core.model.definition;

import cn.tolim.righthand.application.core.media.provider.AudioProviderClient;
import cn.tolim.righthand.application.core.media.provider.ImageProviderClient;
import cn.tolim.righthand.application.core.media.provider.TextProviderClient;
import cn.tolim.righthand.application.core.media.provider.VideoProviderClient;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceProtocols;
import cn.tolim.righthand.support.exception.ServiceException;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ModelProtocolRegistry {
    private final ObjectProvider<ImageProviderClient> images;
    private final ObjectProvider<VideoProviderClient> videos;
    private final ObjectProvider<AudioProviderClient> audios;
    private final ObjectProvider<TextProviderClient> texts;
    private final IRightHandAiModelService models;

    public boolean supports(String type, String protocol) {
        if (protocol == null || protocol.isBlank() || type == null) return false;
        return switch (type) {
            case "image" ->
                images.stream().filter(p -> p.supportsProtocol(protocol)).count() == 1;
            case "video" ->
                videos.stream().filter(p -> p.supportsProtocol(protocol)).count() == 1;
            case "audio" ->
                audios.stream().filter(p -> p.supportsProtocol(protocol)).count() == 1;
            case "text" ->
                texts.stream().filter(p -> p.supportsProtocol(protocol)).count() == 1;
            default -> false;
        };
    }

    public List<Map<String, String>> options(String type) {
        String modelType = type == null ? "" : type.trim().toLowerCase(Locale.ROOT);
        Stream<String> runtimeProtocols = switch (modelType) {
            case "image" ->
                Stream.concat(
                        images.stream().map(ImageProviderClient::protocol),
                        TokenDanceProtocols.IMAGE_PROTOCOLS.stream());
            case "video" ->
                Stream.concat(
                        videos.stream().map(VideoProviderClient::protocol),
                        TokenDanceProtocols.VIDEO_PROTOCOLS.stream());
            case "text" ->
                Stream.concat(
                        texts.stream().map(TextProviderClient::protocol), TokenDanceProtocols.TEXT_PROTOCOLS.stream());
            case "audio" ->
                Stream.concat(
                        audios.stream().map(AudioProviderClient::protocol),
                        Stream.of(
                                "tokendance:ark:tts",
                                "tokendance:ark:tts_ws",
                                TokenDanceProtocols.OPENAI_CHAT_COMPLETIONS));
            default -> {
                log.info("查询协议的模型类型无效: modelType={}", type);
                throw new ServiceException("模型类型不支持");
            }
        };
        Set<String> protocols = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        runtimeProtocols
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(p -> !p.isEmpty())
                .forEach(protocols::add);
        models
                .list(Wrappers.<RightHandAiModel>lambdaQuery()
                        .select(RightHandAiModel::getId, RightHandAiModel::getProtocol)
                        .eq(RightHandAiModel::getModelType, modelType)
                        .eq(RightHandAiModel::getDelFlag, "0")
                        .isNotNull(RightHandAiModel::getProtocol))
                .stream()
                .filter(Objects::nonNull)
                .map(RightHandAiModel::getProtocol)
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(p -> !p.isEmpty())
                .forEach(protocols::add);
        return protocols.stream()
                .filter(p -> supports(modelType, p))
                .map(p -> Map.of("value", p, "label", p))
                .toList();
    }

    public void validate(RightHandAiModel model) {
        if (model.getCapabilities() == null) return;
        String type = model.getModelType();
        if (type == null && model.getId() != null)
            type = models.getById(model.getId()).getModelType();
        for (ModelCapabilityDefinition capability : model.getCapabilities()) {
            ModelRequestParameters.validate(type, capability);
            for (var route : capability.getBindings()) {
                if (Boolean.TRUE.equals(route.getEnabled()) && !supports(type, route.getProtocol())) {
                    log.info("模型协议未实现: modelType={}, protocol={}", type, route.getProtocol());
                    throw new ServiceException("调用协议未实现");
                }
            }
        }
    }
}
