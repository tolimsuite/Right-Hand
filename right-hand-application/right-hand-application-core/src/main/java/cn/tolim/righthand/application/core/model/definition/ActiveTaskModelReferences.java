package cn.tolim.righthand.application.core.model.definition;

import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModelAlias;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiModelAliasMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiModelMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.platform.service.support.ConfiguredModelReferences;
import cn.tolim.righthand.application.core.platform.service.support.ModelReferenceContributor;
import cn.tolim.righthand.support.result.ApiErrorDetails.DependencyReference;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
@RequiredArgsConstructor
public class ActiveTaskModelReferences implements ModelReferenceContributor {
    private final RightHandAiModelMapper models;
    private final RightHandAiModelAliasMapper aliases;
    private final RightHandMediaTaskMapper tasks;

    @Override
    public List<DependencyReference> references(Set<Long> ids, Set<String> capabilities) {
        return page(ids, capabilities, 0, 100).items();
    }

    @Override
    public ReferencePage page(Set<Long> ids, Set<String> capabilities, long offset, int limit) {
        if (ids.isEmpty()) return new ReferencePage(0, List.of());
        Map<String, Long> codes = new LinkedHashMap<>();
        models.selectList(ConfiguredModelReferences.current(Wrappers.<RightHandAiModel>lambdaQuery()
                        .select(RightHandAiModel::getId, RightHandAiModel::getModelCode)
                        .in(RightHandAiModel::getId, ids)))
                .forEach(model -> codes.put(model.getModelCode(), model.getId()));
        aliases.selectList(ConfiguredModelReferences.current(Wrappers.<RightHandAiModelAlias>lambdaQuery()
                        .select(RightHandAiModelAlias::getModelId, RightHandAiModelAlias::getLegacyModelCode)
                        .in(RightHandAiModelAlias::getModelId, ids)))
                .forEach(alias -> codes.put(alias.getLegacyModelCode(), alias.getModelId()));
        if (codes.isEmpty()) return new ReferencePage(0, List.of());
        List<DependencyReference> refs = new ArrayList<>();
        long total = tasks.selectList(
                        ConfiguredModelReferences.current(query(codes.keySet()).select(RightHandMediaTask::getId)))
                .size();
        if (limit == 0 || offset >= total) return new ReferencePage(total, refs);
        for (var task : tasks.selectList(query(codes.keySet())
                .select(RightHandMediaTask::getId, RightHandMediaTask::getModelName, RightHandMediaTask::getStatus)
                .orderByAsc(RightHandMediaTask::getId)
                .last("LIMIT " + limit + " OFFSET " + offset
                        + (TransactionSynchronizationManager.isActualTransactionActive() ? " FOR SHARE" : "")))) {
            refs.add(ConfiguredModelReferences.reference(
                    "ACTIVE_TASK",
                    task.getId(),
                    String.valueOf(task.getId()),
                    "生成任务 " + task.getId(),
                    codes.get(task.getModelName()),
                    null,
                    "EXECUTION_MODEL",
                    "任务仍处于 " + task.getStatus() + "，完成后可重新检查"));
        }
        return new ReferencePage(total, refs);
    }

    private LambdaQueryWrapper<RightHandMediaTask> query(Set<String> codes) {
        return Wrappers.<RightHandMediaTask>lambdaQuery()
                .in(RightHandMediaTask::getModelName, codes)
                .in(
                        RightHandMediaTask::getStatus,
                        MediaTaskStatus.PENDING.name(),
                        MediaTaskStatus.QUEUED.name(),
                        MediaTaskStatus.PROCESSING.name(),
                        MediaTaskStatus.WAIT_CALLBACK.name(),
                        MediaTaskStatus.WAIT_POLL.name());
    }
}
