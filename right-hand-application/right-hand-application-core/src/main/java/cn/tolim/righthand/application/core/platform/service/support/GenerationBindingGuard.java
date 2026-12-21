package cn.tolim.righthand.application.core.platform.service.support;

import cn.tolim.righthand.application.core.platform.domain.RightHandAgent;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModelAlias;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAgentMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiModelAliasMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiModelMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class GenerationBindingGuard {
    private final ModelReferenceGuard modelGuard;
    private final RightHandAiModelMapper models;
    private final RightHandAiModelAliasMapper aliases;
    private final RightHandAgentMapper agents;

    public void lock(Collection<String> modelCodes, Collection<String> agentCodes) {
        Set<String> requested = codes(modelCodes);
        if (!requested.isEmpty()) {
            var selected = models.selectList(Wrappers.<RightHandAiModel>lambdaQuery()
                    .select(RightHandAiModel::getId, RightHandAiModel::getModelCode)
                    .in(RightHandAiModel::getModelCode, requested));
            var legacy = aliases.selectList(Wrappers.<RightHandAiModelAlias>lambdaQuery()
                    .select(RightHandAiModelAlias::getModelId, RightHandAiModelAlias::getLegacyModelCode)
                    .in(RightHandAiModelAlias::getLegacyModelCode, requested));
            Set<String> found =
                    selected.stream().map(RightHandAiModel::getModelCode).collect(Collectors.toSet());
            legacy.forEach(row -> found.add(row.getLegacyModelCode()));
            if (!found.containsAll(requested))
                throw new ServiceException(
                        Messages.get("error.application_core.platform.service.support.generation_binding_guard.1"),
                        400);
            Set<Long> ids =
                    selected.stream().map(RightHandAiModel::getId).collect(Collectors.toCollection(LinkedHashSet::new));
            legacy.forEach(row -> ids.add(row.getModelId()));
            modelGuard.lockModels(ids);
        }
        Set<String> selectedAgents = codes(agentCodes);
        if (!selectedAgents.isEmpty()) {
            List<RightHandAgent> rows = agents.selectList(Wrappers.<RightHandAgent>lambdaQuery()
                    .select(RightHandAgent::getId, RightHandAgent::getDelFlag)
                    .in(RightHandAgent::getAgentCode, selectedAgents)
                    .orderByAsc(RightHandAgent::getId)
                    .last("FOR UPDATE"));
            if (rows.size() != selectedAgents.size() || rows.stream().anyMatch(row -> !"0".equals(row.getDelFlag())))
                throw new ServiceException(
                        Messages.get("error.application_core.platform.service.support.generation_binding_guard.2"),
                        400);
        }
    }

    private Set<String> codes(Collection<String> values) {
        if (values == null || values.size() > 100)
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.support.generation_binding_guard.3"), 400);
        return values.stream()
                .filter(value -> value != null && !value.isBlank())
                .collect(Collectors.toSet());
    }
}
