package cn.tolim.righthand.application.core.skill.service;

import cn.hutool.crypto.digest.DigestUtil;
import cn.tolim.righthand.application.core.media.dto.MediaTaskResponse;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.provider.StructuredOutputSupport;
import cn.tolim.righthand.application.core.media.provider.TextReasoningOptionsResolver;
import cn.tolim.righthand.application.core.media.service.IMediaGenerationService;
import cn.tolim.righthand.application.core.media.service.VerifiedMediaMetadataService;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkill;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillVersion;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillVersionMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class StyleAnalysisService {
    public static final String SKILL_CODE = "style_reference_analysis";
    private static final String TASK_TYPE = "STYLE_REFERENCE_ANALYSIS";
    private static final long MAX_IMAGE_BYTES = 10L * 1024 * 1024;
    private static final Map<String, Integer> FIELD_LIMITS =
            Map.of("assetName", 100, "personalityDesc", 500, "promptText", 4000, "remark", 500);
    private static final String OUTPUT_INSTRUCTIONS = """
            只输出一个 JSON 对象。四个字段都必填，值为非空字符串，不得增加字段或 Markdown。
            assetName 是风格名称，最多100字。personalityDesc 是特征说明，最多500字。
            promptText 是供场景、角色、道具共用的可复用生成提示词，最多4000字。
            remark 是使用建议，最多500字。
            输出示例：
            {"assetName":"柔光水彩","personalityDesc":"低饱和，纸纹细腻，边缘自然晕染","promptText":"低饱和水彩插画，透明色层叠加，自然晕染，细腻纸纹，柔和漫射光","remark":"适用于统一角色、道具和场景的画风"}
            """;

    private final RightHandSkillMapper skillMapper;
    private final RightHandSkillVersionMapper versionMapper;
    private final RightHandMediaTaskMapper taskMapper;
    private final IMediaGenerationService mediaGenerationService;
    private final VerifiedMediaMetadataService metadata;
    private final RedissonClient redissonClient;

    public AnalysisStatus submit(String imageUrl, String requestId, Long userId) {
        if (!metadata.isConfiguredStorageUrl(imageUrl)) {
            throw new ServiceException(Messages.get("error.application_core.skill.service.style_analysis_service.1"));
        }
        RLock lock = redissonClient.getLock("style-analysis:submit:" + userId);
        try {
            if (!lock.tryLock(5, TimeUnit.SECONDS)) {
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.style_analysis_service.2"), 409);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ServiceException(Messages.get("error.application_core.skill.service.style_analysis_service.3"));
        }
        try {
            return submitForUser(imageUrl, requestId, userId);
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private AnalysisStatus submitForUser(String imageUrl, String requestId, Long userId) {
        String callId = DigestUtil.sha256Hex(TASK_TYPE + "|" + userId + "|" + requestId + "|" + imageUrl);
        RightHandMediaTask previous = taskMapper
                .selectList(Wrappers.<RightHandMediaTask>lambdaQuery()
                        .select(RightHandMediaTask::getId)
                        .eq(RightHandMediaTask::getUserId, userId)
                        .eq(RightHandMediaTask::getBizTaskType, TASK_TYPE)
                        .eq(RightHandMediaTask::getIdempotencyKey, callId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (previous != null) {
            return status(previous.getId(), userId);
        }
        if (findActiveTask(userId) != null) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.style_analysis_service.4"), 409);
        }
        var image = metadata.inspect(imageUrl, "image");
        if (image.sizeBytes() > MAX_IMAGE_BYTES || !Set.of("jpg", "jpeg", "png").contains(image.format())) {
            throw new ServiceException(Messages.get("error.application_core.skill.service.style_analysis_service.5"));
        }
        RightHandSkill skill = skillMapper.selectOne(Wrappers.<RightHandSkill>lambdaQuery()
                .eq(RightHandSkill::getSkillCode, SKILL_CODE)
                .eq(RightHandSkill::getDelFlag, "0")
                .eq(RightHandSkill::getStatus, "0"));
        RightHandSkillVersion version = skill == null || skill.getCurrentVersionId() == null
                ? null
                : versionMapper.selectById(skill.getCurrentVersionId());
        String prompt = version == null ? (skill == null ? null : skill.getSystemPrompt()) : version.getSystemPrompt();
        String model = version == null ? (skill == null ? null : skill.getModelCode()) : version.getModelCode();
        if (prompt == null || prompt.isBlank() || model == null || model.isBlank()) {
            throw new ServiceException(Messages.get("error.application_core.skill.service.style_analysis_service.6"));
        }

        MediaTextGenerateRequest.TextContentPart text = new MediaTextGenerateRequest.TextContentPart();
        text.setType("text");
        text.setText(prompt + "\n\n" + OUTPUT_INSTRUCTIONS + "\n分析这张参考图，严格使用示例的四个字段名，不要增加、改名或翻译字段。");
        MediaTextGenerateRequest.TextContentPart picture = new MediaTextGenerateRequest.TextContentPart();
        picture.setType("image");
        picture.setUrl(imageUrl);
        MediaTextGenerateRequest.TextMessageItem user = new MediaTextGenerateRequest.TextMessageItem();
        user.setRole("user");
        user.setParts(List.of(text, picture));

        MediaTextGenerateRequest request = new MediaTextGenerateRequest();
        request.setUserId(userId);
        request.setModelName(model);
        request.setStrictModelSelection(true);
        request.setBizTaskType(TASK_TYPE);
        request.setBizTaskId(skill.getId());
        request.setCallId(callId);
        request.setStream(false);
        request.setRequireNativeNonStream(true);
        request.setReasoningEnabled(false);
        request.setMessages(List.of(user));
        request.setOptions(Map.of(
                StructuredOutputSupport.ENABLED_KEY, true, TextReasoningOptionsResolver.MAX_OUTPUT_TOKENS_KEY, 2048));
        return toStatus(mediaGenerationService.submitText(request));
    }

    public ActiveAnalysis active(Long userId) {
        RightHandMediaTask task = findActiveTask(userId);
        return task == null ? null : new ActiveAnalysis(task.getId().toString(), referenceImage(task));
    }

    private RightHandMediaTask findActiveTask(Long userId) {
        return taskMapper
                .selectList(Wrappers.<RightHandMediaTask>lambdaQuery()
                        .select(RightHandMediaTask::getId, RightHandMediaTask::getRequestJson)
                        .eq(RightHandMediaTask::getUserId, userId)
                        .eq(RightHandMediaTask::getBizTaskType, TASK_TYPE)
                        .notIn(
                                RightHandMediaTask::getStatus,
                                MediaTaskStatus.SUCCEEDED.name(),
                                MediaTaskStatus.FAILED.name(),
                                MediaTaskStatus.CANCELLED.name())
                        .orderByDesc(RightHandMediaTask::getId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
    }

    private String referenceImage(RightHandMediaTask task) {
        try {
            var request = JSON.parseObject(task.getRequestJson(), MediaTextGenerateRequest.class);
            return request.getMessages().stream()
                    .filter(message -> message != null && message.getParts() != null)
                    .flatMap(message -> message.getParts().stream())
                    .filter(part -> part != null && "image".equals(part.getType()))
                    .map(MediaTextGenerateRequest.TextContentPart::getUrl)
                    .filter(url -> url != null && metadata.isConfiguredStorageUrl(url))
                    .findFirst()
                    .orElse(null);
        } catch (RuntimeException invalidSnapshot) {
            return null;
        }
    }

    public AnalysisStatus status(Long taskId, Long userId) {
        RightHandMediaTask task = taskMapper.selectOne(Wrappers.<RightHandMediaTask>lambdaQuery()
                .select(RightHandMediaTask::getId)
                .eq(RightHandMediaTask::getId, taskId)
                .eq(RightHandMediaTask::getUserId, userId)
                .eq(RightHandMediaTask::getBizTaskType, TASK_TYPE));
        if (task == null) {
            throw new ServiceException(Messages.get("error.application_core.skill.service.style_analysis_service.7"));
        }
        return toStatus(mediaGenerationService.queryTaskLocal(taskId));
    }

    private AnalysisStatus toStatus(MediaTaskResponse task) {
        if (task == null) {
            throw new ServiceException(Messages.get("error.application_core.skill.service.style_analysis_service.7"));
        }
        String id = task.getTaskId().toString();
        return switch (task.getStatus()) {
            case "SUCCEEDED" -> completed(id, task.getTextContent());
            case "FAILED", "CANCELLED" ->
                new AnalysisStatus(
                        id, "FAILED", null, task.getUserMessage() == null ? "风格解析失败，可重试或手动填写" : task.getUserMessage());
            default -> new AnalysisStatus(id, "PENDING", null, null);
        };
    }

    private AnalysisStatus completed(String taskId, String text) {
        try {
            if (text == null || text.length() > 32_000) {
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.skill.service.style_analysis_service.8"));
            }
            String body = text.strip();
            if (body.matches("(?is)^" + (char) 96 + "{3}json\\s+.*\\s+" + (char) 96 + "{3}$")) {
                body = body.substring(body.indexOf('\n') + 1, body.length() - 3).strip();
            }
            JSONObject fields = JSON.parseObject(body);
            if (fields == null || !fields.keySet().equals(FIELD_LIMITS.keySet())) {
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.skill.service.style_analysis_service.9"));
            }
            FIELD_LIMITS.forEach((name, limit) -> {
                if (!(fields.get(name) instanceof String value)
                        || value.isBlank()
                        || value.strip().length() > limit) {
                    throw new IllegalArgumentException(
                            Messages.get("error.application_core.skill.service.style_analysis_service.10"));
                }
                fields.put(name, value.strip());
            });
            return new AnalysisStatus(
                    taskId,
                    "SUCCEEDED",
                    new StyleResult(
                            fields.getString("assetName"),
                            fields.getString("personalityDesc"),
                            fields.getString("promptText"),
                            fields.getString("remark")),
                    null);
        } catch (RuntimeException invalid) {
            return new AnalysisStatus(taskId, "FAILED", null, "模型未返回有效的风格资料，可重试或手动填写");
        }
    }

    public record StyleResult(String assetName, String personalityDesc, String promptText, String remark) {}

    public record AnalysisStatus(String taskId, String status, StyleResult result, String message) {}

    public record ActiveAnalysis(String taskId, String imageUrl) {}
}
