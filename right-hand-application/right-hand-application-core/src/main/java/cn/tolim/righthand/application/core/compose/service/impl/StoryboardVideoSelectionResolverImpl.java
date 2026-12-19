package cn.tolim.righthand.application.core.compose.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.tolim.righthand.application.core.compose.service.StoryboardVideoSelectionResolver;
import cn.tolim.righthand.application.core.enums.GenTypeEnum;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.mapper.RightHandGenRecordMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class StoryboardVideoSelectionResolverImpl implements StoryboardVideoSelectionResolver {

    private static final String DEL_FLAG_NORMAL = "0";
    private static final int GEN_STATUS_SUCCESS = 1;
    private static final int SELECTED_YES = 1;
    private static final List<String> VIDEO_GEN_TYPES = List.of(
            GenTypeEnum.I2V.getValue(),
            GenTypeEnum.MULTI.getValue(),
            GenTypeEnum.EDGE.getValue(),
            GenTypeEnum.UPLOAD_VIDEO.getValue(),
            GenTypeEnum.COMPOSE.getValue());

    private final IRightHandStoryboardService rightHandStoryboardService;
    private final RightHandGenRecordMapper rightHandGenRecordMapper;

    @Override
    public Map<Long, RightHandGenRecord> resolve(
            Long projectId, Long episodeId, Long userId, Collection<Long> storyboardIds) {
        if (projectId == null || episodeId == null || userId == null || CollectionUtil.isEmpty(storyboardIds)) {
            return Map.of();
        }
        Set<Long> distinctIds = new LinkedHashSet<>();
        for (Long storyboardId : storyboardIds) {
            if (storyboardId != null) {
                distinctIds.add(storyboardId);
            }
        }
        if (distinctIds.isEmpty()) {
            return Map.of();
        }
        List<RightHandStoryboard> storyboards =
                rightHandStoryboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                        .select(RightHandStoryboard::getId, RightHandStoryboard::getFinalVideoId)
                        .eq(RightHandStoryboard::getProjectId, projectId)
                        .eq(RightHandStoryboard::getEpisodeId, episodeId)
                        .eq(RightHandStoryboard::getUserId, userId)
                        .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                        .in(RightHandStoryboard::getId, distinctIds));
        if (CollectionUtil.isEmpty(storyboards)) {
            return Map.of();
        }
        return resolveRecords(storyboards, userId);
    }

    private Map<Long, RightHandGenRecord> resolveRecords(List<RightHandStoryboard> storyboards, Long userId) {
        Set<Long> storyboardIds = new LinkedHashSet<>();
        for (RightHandStoryboard storyboard : storyboards) {
            storyboardIds.add(storyboard.getId());
        }
        List<RightHandGenRecord> records =
                rightHandGenRecordMapper.selectList(new LambdaQueryWrapper<RightHandGenRecord>()
                        .select(
                                RightHandGenRecord::getId,
                                RightHandGenRecord::getStoryboardId,
                                RightHandGenRecord::getFileUrl,
                                RightHandGenRecord::getVideoDuration,
                                RightHandGenRecord::getIsSelected,
                                RightHandGenRecord::getGenType,
                                RightHandGenRecord::getUpdateTime)
                        .eq(RightHandGenRecord::getUserId, userId)
                        .in(RightHandGenRecord::getStoryboardId, storyboardIds)
                        .in(RightHandGenRecord::getGenType, VIDEO_GEN_TYPES)
                        .eq(RightHandGenRecord::getStatus, GEN_STATUS_SUCCESS)
                        .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL)
                        .isNotNull(RightHandGenRecord::getFileUrl)
                        .orderByAsc(RightHandGenRecord::getId));
        Map<Long, RightHandGenRecord> byId = new HashMap<>();
        Map<Long, RightHandGenRecord> latestByStoryboard = new HashMap<>();
        Map<Long, RightHandGenRecord> latestSelectedByStoryboard = new HashMap<>();
        Map<Long, RightHandGenRecord> latestSelectedComposeByStoryboard = new HashMap<>();
        for (RightHandGenRecord record : records) {
            byId.put(record.getId(), record);
            latestByStoryboard.put(record.getStoryboardId(), record);
            if (Objects.equals(record.getIsSelected(), SELECTED_YES)) {
                latestSelectedByStoryboard.put(record.getStoryboardId(), record);
                if (GenTypeEnum.COMPOSE.getValue().equals(record.getGenType())) {
                    latestSelectedComposeByStoryboard.put(record.getStoryboardId(), record);
                }
            }
        }
        Map<Long, RightHandGenRecord> result = new HashMap<>();
        for (RightHandStoryboard storyboard : storyboards) {
            RightHandGenRecord selectedCompose = latestSelectedComposeByStoryboard.get(storyboard.getId());
            RightHandGenRecord selectedOriginal =
                    storyboard.getFinalVideoId() == null ? null : byId.get(storyboard.getFinalVideoId());
            RightHandGenRecord chosen = chooseLatestSelection(selectedOriginal, selectedCompose);
            if (chosen == null) {
                chosen = latestSelectedByStoryboard.get(storyboard.getId());
            }
            if (chosen == null) {
                chosen = latestByStoryboard.get(storyboard.getId());
            }
            if (chosen != null) {
                result.put(storyboard.getId(), chosen);
            }
        }
        return result;
    }

    RightHandGenRecord chooseLatestSelection(RightHandGenRecord original, RightHandGenRecord compose) {
        if (original == null) {
            return compose;
        }
        if (compose == null) {
            return original;
        }
        Date originalTime = original.getUpdateTime();
        Date composeTime = compose.getUpdateTime();
        if (originalTime != null && composeTime != null && !originalTime.equals(composeTime)) {
            return originalTime.after(composeTime) ? original : compose;
        }
        return original.getId() >= compose.getId() ? original : compose;
    }
}
