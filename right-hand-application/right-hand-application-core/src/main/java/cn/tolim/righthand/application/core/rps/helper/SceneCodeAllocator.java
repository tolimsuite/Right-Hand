package cn.tolim.righthand.application.core.rps.helper;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandScenePlot;
import cn.tolim.righthand.application.core.platform.service.IRightHandScenePlotService;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.List;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class SceneCodeAllocator {
    private final Long projectId;
    private final Long episodeId;
    private int counter;

    public SceneCodeAllocator(Long projectId, Long episodeId, IRightHandScenePlotService scenePlotService) {
        this.projectId = projectId;
        this.episodeId = episodeId;
        this.counter = computeMaxExistingSceneCode(scenePlotService);
        log.info(Messages.get("log.application_core.rps.helper.scene_code_allocator.1", projectId, episodeId, counter));
    }

    public String next() {
        counter++;
        return String.format("%03d", counter);
    }

    private int computeMaxExistingSceneCode(IRightHandScenePlotService scenePlotService) {
        LambdaQueryWrapper<RightHandScenePlot> q = Wrappers.lambdaQuery();
        q.select(RightHandScenePlot::getId, RightHandScenePlot::getSceneCode);
        q.eq(RightHandScenePlot::getProjectId, projectId);
        if (Objects.nonNull(episodeId)) {
            q.eq(RightHandScenePlot::getEpisodeId, episodeId);
        }
        q.eq(RightHandScenePlot::getDelFlag, "0");
        List<RightHandScenePlot> existing = scenePlotService.list(q);

        int max = 0;
        for (RightHandScenePlot p : existing) {
            int v = parseCode(p.getSceneCode());
            if (v > max) {
                max = v;
            }
        }
        return max;
    }

    private static int parseCode(String code) {
        if (StrUtil.isBlank(code)) {
            return 0;
        }
        try {
            return Integer.parseInt(code.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
