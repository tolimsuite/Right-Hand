package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.application.core.platform.service.IStoryboardSceneSnapshotService;
import cn.tolim.righthand.communal.utils.AssetNameNormalizer;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class StoryboardSceneSnapshotServiceImpl implements IStoryboardSceneSnapshotService {
    private static final String DEL_FLAG_NORMAL = "0";
    private static final String SCENE_NAME_KEY = "场景名称";
    private static final int PAGE_SIZE = 500;
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Autowired
    private IRightHandStoryboardService storyboardService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int synchronizeSceneName(Long projectId, Long userId, String oldName, String newName) {
        String oldNameKey = AssetNameNormalizer.normalize(oldName);
        if (projectId == null || userId == null || StrUtil.isBlank(oldNameKey) || StrUtil.isBlank(newName)) {
            return 0;
        }

        int updatedCount = 0;
        long cursor = 0L;
        while (true) {
            List<RightHandStoryboard> page = storyboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                    .select(RightHandStoryboard::getId, RightHandStoryboard::getScriptParams)
                    .eq(RightHandStoryboard::getProjectId, projectId)
                    .eq(RightHandStoryboard::getUserId, userId)
                    .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                    .gt(RightHandStoryboard::getId, cursor)
                    .orderByAsc(RightHandStoryboard::getId)
                    .last("LIMIT " + PAGE_SIZE));
            if (CollectionUtil.isEmpty(page)) {
                break;
            }

            List<RightHandStoryboard> updates = new ArrayList<>();
            for (RightHandStoryboard storyboard : page) {
                cursor = storyboard.getId();
                String updatedParams =
                        replaceMatchingSnapshot(storyboard.getId(), storyboard.getScriptParams(), oldNameKey, newName);
                if (updatedParams == null) {
                    continue;
                }
                RightHandStoryboard update = new RightHandStoryboard();
                update.setId(storyboard.getId());
                update.setScriptParams(updatedParams);
                update.setUpdateTime(DateUtils.getNowDate());
                update.setUpdateBy(String.valueOf(userId));
                updates.add(update);
            }
            if (CollectionUtil.isNotEmpty(updates) && !storyboardService.updateBatchById(updates, PAGE_SIZE)) {
                log.error(Messages.get(
                        "log.application_core.platform.service.impl.storyboard_scene_snapshot_service_impl.1",
                        projectId,
                        userId,
                        updates.size()));
                throw new ServiceException(Messages.get(
                        "error.application_core.platform.service.impl.storyboard_scene_snapshot_service_impl.1"));
            }
            updatedCount += updates.size();
            if (page.size() < PAGE_SIZE) {
                break;
            }
        }
        return updatedCount;
    }

    private String replaceMatchingSnapshot(Long storyboardId, String scriptParams, String oldNameKey, String newName) {
        if (StrUtil.isBlank(scriptParams)) {
            return null;
        }
        try {
            JsonNode parsed = OBJECT_MAPPER.readTree(scriptParams);
            if (!(parsed instanceof ObjectNode params)) {
                return null;
            }
            String snapshotName = params.path(SCENE_NAME_KEY).asText("");
            if (!oldNameKey.equals(AssetNameNormalizer.normalize(snapshotName))) {
                return null;
            }
            params.put(SCENE_NAME_KEY, newName);
            return OBJECT_MAPPER.writeValueAsString(params);
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.platform.service.impl.storyboard_scene_snapshot_service_impl.2",
                    storyboardId,
                    e.getMessage()));
            return null;
        }
    }
}
