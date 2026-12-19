package cn.tolim.righthand.application.core.rps.assembler;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.application.core.rps.enums.VideoPromptContinuityMode;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardPromptBatchAligner;
import cn.tolim.righthand.support.exception.ServiceException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class StoryboardVideoPromptContinuityAssembler {
    private static final String DEL_FLAG_NORMAL = "0";
    private static final String CONTEXT_SCHEMA = "video_prompt_continuity_v1";
    private static final String CONTEXT_TITLE = "\n【跨镜连续性上下文】\n";
    private static final String SOURCE_ROOT = "ROOT";
    private static final String SOURCE_BATCH_PREVIOUS = "BATCH_PREVIOUS";
    private static final String SOURCE_EXTERNAL_PREVIOUS = "EXTERNAL_PREVIOUS";

    private final IRightHandStoryboardService storyboardService;
    private final ObjectMapper objectMapper;

    public ContinuityContext resolve(
            Long projectId,
            Long episodeId,
            Long userId,
            List<RightHandStoryboard> targets,
            String modeValue,
            Long previousStoryboardId,
            boolean singleSelection,
            boolean imagePromptColumn) {
        VideoPromptContinuityMode mode = parseMode(modeValue);
        if (VideoPromptContinuityMode.NONE.equals(mode)) {
            return ContinuityContext.disabled();
        }
        if (CollectionUtil.isEmpty(targets)) {
            log.error("视频提示词连续性目标为空: projectId={}, episodeId={}, userId={}", projectId, episodeId, userId);
            throw new ServiceException("分镜不能为空");
        }

        List<RightHandStoryboard> episodeStoryboards =
                loadEpisodeStoryboards(projectId, episodeId, userId, imagePromptColumn);
        Map<Long, Integer> positionById = new LinkedHashMap<>();
        for (int i = 0; i < episodeStoryboards.size(); i++) {
            positionById.put(episodeStoryboards.get(i).getId(), i);
        }

        Set<Long> targetIds = new LinkedHashSet<>();
        for (RightHandStoryboard target : targets) {
            targetIds.add(target.getId());
        }

        if (singleSelection) {
            validateSingleSelection(
                    targets.get(0), previousStoryboardId, episodeStoryboards, positionById, imagePromptColumn);
        } else if (Objects.nonNull(previousStoryboardId)) {
            log.info(
                    "批量视频提示词忽略 previousStoryboardId: projectId={}, episodeId={}, previousStoryboardId={}",
                    projectId,
                    episodeId,
                    previousStoryboardId);
        }

        List<ContinuityLink> links = new ArrayList<>(targets.size());
        for (RightHandStoryboard target : targets) {
            Integer position = positionById.get(target.getId());
            if (Objects.isNull(position)) {
                log.error(
                        "连续性分镜不在权威序列: projectId={}, episodeId={}, storyboardId={}",
                        projectId,
                        episodeId,
                        target.getId());
                throw new ServiceException("分镜已变更");
            }
            String targetShotKey = StoryboardPromptBatchAligner.buildShotKey(target.getId());
            if (position == 0) {
                links.add(new ContinuityLink(targetShotKey, SOURCE_ROOT, null, null));
                continue;
            }

            RightHandStoryboard previous = episodeStoryboards.get(position - 1);
            String previousShotKey = StoryboardPromptBatchAligner.buildShotKey(previous.getId());
            if (targetIds.contains(previous.getId())) {
                links.add(new ContinuityLink(targetShotKey, SOURCE_BATCH_PREVIOUS, previousShotKey, null));
                continue;
            }

            String previousPrompt = effectivePrompt(previous, imagePromptColumn);
            if (StrUtil.isBlank(previousPrompt)) {
                log.error(
                        "视频提示词前镜缺失: projectId={}, episodeId={}, targetId={}, previousId={}, promptColumn={}",
                        projectId,
                        episodeId,
                        target.getId(),
                        previous.getId(),
                        imagePromptColumn ? "video_prompt_image" : "video_prompt");
                throw new ServiceException("前镜提示词缺失");
            }
            links.add(new ContinuityLink(targetShotKey, SOURCE_EXTERNAL_PREVIOUS, previousShotKey, previousPrompt));
        }
        return new ContinuityContext(CONTEXT_SCHEMA, true, List.copyOf(links));
    }

    public ContinuityContext restore(String modeValue, Object snapshotValue, List<RightHandStoryboard> targets) {
        VideoPromptContinuityMode mode = parseMode(modeValue);
        if (VideoPromptContinuityMode.NONE.equals(mode)) {
            return ContinuityContext.disabled();
        }
        if (Objects.isNull(snapshotValue) || CollectionUtil.isEmpty(targets)) {
            log.error("视频提示词连续性快照缺失: targetCount={}", CollectionUtil.isEmpty(targets) ? 0 : targets.size());
            throw new ServiceException("连续上下文异常");
        }

        ContinuityContext context;
        try {
            context = objectMapper.convertValue(snapshotValue, ContinuityContext.class);
        } catch (IllegalArgumentException e) {
            log.error("视频提示词连续性快照解析失败", e);
            throw new ServiceException("连续上下文异常");
        }
        if (!Objects.equals(CONTEXT_SCHEMA, context.schema())
                || !context.enabled()
                || Objects.isNull(context.links())
                || context.links().size() != targets.size()) {
            log.error(
                    "视频提示词连续性快照结构无效: schema={}, enabled={}, linkCount={}, targetCount={}",
                    context.schema(),
                    context.enabled(),
                    Objects.isNull(context.links()) ? 0 : context.links().size(),
                    targets.size());
            throw new ServiceException("连续上下文异常");
        }

        Set<String> expectedTargetShotKeys = new LinkedHashSet<>();
        for (RightHandStoryboard target : targets) {
            expectedTargetShotKeys.add(StoryboardPromptBatchAligner.buildShotKey(target.getId()));
        }
        Set<String> restoredTargetShotKeys = new LinkedHashSet<>();
        for (int i = 0; i < targets.size(); i++) {
            String expectedTargetKey =
                    StoryboardPromptBatchAligner.buildShotKey(targets.get(i).getId());
            ContinuityLink link = context.links().get(i);
            if (Objects.isNull(link)
                    || !Objects.equals(expectedTargetKey, link.targetShotKey())
                    || !restoredTargetShotKeys.add(link.targetShotKey())
                    || !isLinkValid(link, context.links(), expectedTargetShotKeys, i)) {
                log.error(
                        "视频提示词连续性快照关系无效: index={}, expectedTargetKey={}, actualTargetKey={}, source={}, previousShotKey={}",
                        i,
                        expectedTargetKey,
                        Objects.isNull(link) ? null : link.targetShotKey(),
                        Objects.isNull(link) ? null : link.source(),
                        Objects.isNull(link) ? null : link.previousShotKey());
                throw new ServiceException("连续上下文异常");
            }
        }
        return new ContinuityContext(CONTEXT_SCHEMA, true, List.copyOf(context.links()));
    }

    public String appendContext(String userContent, ContinuityContext context) {
        if (Objects.isNull(context) || !context.enabled()) {
            return userContent;
        }
        try {
            return userContent + CONTEXT_TITLE + objectMapper.writeValueAsString(context) + '\n';
        } catch (JsonProcessingException e) {
            log.error("视频提示词连续性上下文序列化失败", e);
            throw new ServiceException("连续上下文异常");
        }
    }

    private VideoPromptContinuityMode parseMode(String modeValue) {
        return VideoPromptContinuityMode.fromValue(modeValue).orElseThrow(() -> {
            log.error("视频提示词连续性模式无效: continuityMode={}", StrUtil.sub(StrUtil.nullToEmpty(modeValue), 0, 64));
            return new ServiceException("连续模式无效");
        });
    }

    private boolean isLinkValid(
            ContinuityLink link, List<ContinuityLink> links, Set<String> targetShotKeys, int index) {
        if (SOURCE_ROOT.equals(link.source())) {
            return index == 0 && Objects.isNull(link.previousShotKey()) && Objects.isNull(link.previousPrompt());
        }
        if (SOURCE_BATCH_PREVIOUS.equals(link.source())) {
            return index > 0
                    && Objects.equals(links.get(index - 1).targetShotKey(), link.previousShotKey())
                    && Objects.isNull(link.previousPrompt());
        }
        if (SOURCE_EXTERNAL_PREVIOUS.equals(link.source())) {
            return StrUtil.isNotBlank(link.previousShotKey())
                    && !targetShotKeys.contains(link.previousShotKey())
                    && StrUtil.isNotBlank(link.previousPrompt());
        }
        return false;
    }

    private void validateSingleSelection(
            RightHandStoryboard target,
            Long previousStoryboardId,
            List<RightHandStoryboard> episodeStoryboards,
            Map<Long, Integer> positionById,
            boolean imagePromptColumn) {
        Integer position = positionById.get(target.getId());
        if (Objects.isNull(position)) {
            log.error("单镜连续性分镜不在权威序列: storyboardId={}", target.getId());
            throw new ServiceException("分镜已变更");
        }
        if (position == 0) {
            log.info("单镜连续性拒绝首镜: storyboardId={}", target.getId());
            throw new ServiceException("首镜无上一镜");
        }
        if (Objects.isNull(previousStoryboardId)) {
            log.info("单镜连续性缺少上一镜: storyboardId={}", target.getId());
            throw new ServiceException("请选择上一镜");
        }

        RightHandStoryboard previous = episodeStoryboards.get(position - 1);
        if (!Objects.equals(previous.getId(), previousStoryboardId)) {
            log.info(
                    "单镜连续性上一镜不匹配: storyboardId={}, expectedPreviousId={}, actualPreviousId={}",
                    target.getId(),
                    previous.getId(),
                    previousStoryboardId);
            throw new ServiceException("上一镜不匹配");
        }
        if (StrUtil.isBlank(effectivePrompt(previous, imagePromptColumn))) {
            log.info(
                    "单镜连续性上一镜提示词缺失: storyboardId={}, previousStoryboardId={}, promptColumn={}",
                    target.getId(),
                    previousStoryboardId,
                    imagePromptColumn ? "video_prompt_image" : "video_prompt");
            throw new ServiceException("前镜提示词缺失");
        }
    }

    private List<RightHandStoryboard> loadEpisodeStoryboards(
            Long projectId, Long episodeId, Long userId, boolean imagePromptColumn) {
        LambdaQueryWrapper<RightHandStoryboard> wrapper = Wrappers.lambdaQuery();
        if (imagePromptColumn) {
            wrapper.select(
                    RightHandStoryboard::getId,
                    RightHandStoryboard::getSortOrder,
                    RightHandStoryboard::getVideoPromptImage);
        } else {
            wrapper.select(
                    RightHandStoryboard::getId, RightHandStoryboard::getSortOrder, RightHandStoryboard::getVideoPrompt);
        }
        wrapper.eq(RightHandStoryboard::getProjectId, projectId)
                .eq(RightHandStoryboard::getEpisodeId, episodeId)
                .eq(RightHandStoryboard::getUserId, userId)
                .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                .orderByAsc(RightHandStoryboard::getSortOrder)
                .orderByAsc(RightHandStoryboard::getId);
        return storyboardService.list(wrapper);
    }

    private String effectivePrompt(RightHandStoryboard storyboard, boolean imagePromptColumn) {
        return imagePromptColumn ? storyboard.getVideoPromptImage() : storyboard.getVideoPrompt();
    }

    public record ContinuityContext(String schema, boolean enabled, List<ContinuityLink> links) {
        public static ContinuityContext disabled() {
            return new ContinuityContext(CONTEXT_SCHEMA, false, List.of());
        }
    }

    public record ContinuityLink(String targetShotKey, String source, String previousShotKey, String previousPrompt) {}
}
