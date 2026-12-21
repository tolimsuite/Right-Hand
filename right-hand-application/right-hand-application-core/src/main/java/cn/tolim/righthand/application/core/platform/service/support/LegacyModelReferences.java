package cn.tolim.righthand.application.core.platform.service.support;

import cn.tolim.righthand.application.core.platform.domain.RightHandAgent;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiVoiceLibrary;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenAgentPool;
import cn.tolim.righthand.application.core.platform.domain.RightHandProjectGenConfig;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAgentMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiModelMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiVoiceLibraryMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandGenAgentPoolMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandProjectGenConfigMapper;
import cn.tolim.righthand.support.result.ApiErrorDetails.DependencyReference;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
@RequiredArgsConstructor
public class LegacyModelReferences implements ModelReferenceContributor {
    private final RightHandAiModelMapper models;
    private final RightHandAgentMapper agents;
    private final RightHandGenAgentPoolMapper matrix;
    private final RightHandProjectGenConfigMapper projects;
    private final RightHandAiVoiceLibraryMapper voices;

    @Override
    public List<DependencyReference> references(Set<Long> ids, Set<String> capabilities) {
        return page(ids, capabilities, 0, 100).items();
    }

    @Override
    public ReferencePage page(Set<Long> ids, Set<String> capabilities, long offset, int limit) {
        if (ids.isEmpty() || !capabilities.isEmpty()) return new ReferencePage(0, List.of());
        Map<String, Long> codes = models
                .selectList(ConfiguredModelReferences.current(Wrappers.<RightHandAiModel>lambdaQuery()
                        .select(RightHandAiModel::getId, RightHandAiModel::getModelCode)
                        .in(RightHandAiModel::getId, ids)))
                .stream()
                .collect(Collectors.toMap(RightHandAiModel::getModelCode, RightHandAiModel::getId));
        if (codes.isEmpty()) return new ReferencePage(0, List.of());
        List<DependencyReference> refs = new ArrayList<>();
        long total = 0;
        long count = agents.selectList(ConfiguredModelReferences.current(
                        agentQuery(codes.keySet()).select(RightHandAgent::getId)))
                .size();
        if (offset < count && refs.size() < limit)
            for (var row : agents.selectList(agentQuery(codes.keySet())
                    .select(
                            RightHandAgent::getId,
                            RightHandAgent::getAgentCode,
                            RightHandAgent::getName,
                            RightHandAgent::getModelCode)
                    .orderByAsc(RightHandAgent::getId)
                    .last(pageSql(offset, limit - refs.size())))) {
                refs.add(ConfiguredModelReferences.reference(
                        "LEGACY_AGENT",
                        row.getId(),
                        row.getAgentCode(),
                        row.getName(),
                        codes.get(row.getModelCode()),
                        null,
                        "DEFAULT_MODEL",
                        "智能体仍配置此默认模型"));
            }
        total += count;
        offset = Math.max(0, offset - count);
        count = matrix.selectList(ConfiguredModelReferences.current(
                        matrixQuery(codes.keySet()).select(RightHandGenAgentPool::getId)))
                .size();
        if (offset < count && refs.size() < limit)
            for (var row : matrix.selectList(matrixQuery(codes.keySet())
                    .select(
                            RightHandGenAgentPool::getId,
                            RightHandGenAgentPool::getAgentCode,
                            RightHandGenAgentPool::getBizCategoryCode,
                            RightHandGenAgentPool::getModelCode,
                            RightHandGenAgentPool::getStrategy)
                    .orderByAsc(RightHandGenAgentPool::getId)
                    .last(pageSql(offset, limit - refs.size())))) {
                refs.add(ConfiguredModelReferences.reference(
                        "GENERATION_MATRIX",
                        row.getId(),
                        row.getBizCategoryCode(),
                        row.getAgentCode() + " / " + row.getStrategy(),
                        codes.get(row.getModelCode()),
                        null,
                        "DEFAULT_MODEL",
                        "生成策略仍配置此默认模型"));
            }
        total += count;
        offset = Math.max(0, offset - count);
        count = projects.selectList(ConfiguredModelReferences.current(
                        projectQuery(codes.keySet()).select(RightHandProjectGenConfig::getId)))
                .size();
        if (offset < count && refs.size() < limit)
            for (var row : projects.selectList(projectQuery(codes.keySet())
                    .select(
                            RightHandProjectGenConfig::getId,
                            RightHandProjectGenConfig::getProjectId,
                            RightHandProjectGenConfig::getSceneCode,
                            RightHandProjectGenConfig::getModelCode)
                    .orderByAsc(RightHandProjectGenConfig::getId)
                    .last(pageSql(offset, limit - refs.size())))) {
                refs.add(ConfiguredModelReferences.reference(
                        "PROJECT_CONFIG",
                        row.getId(),
                        row.getSceneCode(),
                        "项目 " + row.getProjectId(),
                        codes.get(row.getModelCode()),
                        null,
                        "DEFAULT_MODEL",
                        "项目生成配置仍引用此模型"));
            }
        total += count;
        offset = Math.max(0, offset - count);
        count = voices.selectList(
                        ConfiguredModelReferences.current(voiceQuery(ids).select(RightHandAiVoiceLibrary::getId)))
                .size();
        if (offset < count && refs.size() < limit)
            for (var row : voices.selectList(voiceQuery(ids)
                    .select(
                            RightHandAiVoiceLibrary::getId,
                            RightHandAiVoiceLibrary::getVoiceCode,
                            RightHandAiVoiceLibrary::getVoiceName,
                            RightHandAiVoiceLibrary::getModelId)
                    .orderByAsc(RightHandAiVoiceLibrary::getId)
                    .last(pageSql(offset, limit - refs.size())))) {
                refs.add(ConfiguredModelReferences.reference(
                        "VOICE",
                        row.getId(),
                        row.getVoiceCode(),
                        row.getVoiceName(),
                        row.getModelId(),
                        null,
                        "OWNER_MODEL",
                        "启用音色仍归属于此模型"));
            }
        return new ReferencePage(total + count, refs);
    }

    private static String pageSql(long offset, int count) {
        return "LIMIT " + count + " OFFSET " + offset
                + (TransactionSynchronizationManager.isActualTransactionActive() ? " FOR SHARE" : "");
    }

    private static LambdaQueryWrapper<RightHandAgent> agentQuery(Set<String> codes) {
        return Wrappers.<RightHandAgent>lambdaQuery()
                .in(RightHandAgent::getModelCode, codes)
                .eq(RightHandAgent::getDelFlag, "0");
    }

    private static LambdaQueryWrapper<RightHandGenAgentPool> matrixQuery(Set<String> codes) {
        return Wrappers.<RightHandGenAgentPool>lambdaQuery()
                .in(RightHandGenAgentPool::getModelCode, codes)
                .eq(RightHandGenAgentPool::getDelFlag, "0");
    }

    private static LambdaQueryWrapper<RightHandProjectGenConfig> projectQuery(Set<String> codes) {
        return Wrappers.<RightHandProjectGenConfig>lambdaQuery()
                .in(RightHandProjectGenConfig::getModelCode, codes)
                .eq(RightHandProjectGenConfig::getDelFlag, "0");
    }

    private static LambdaQueryWrapper<RightHandAiVoiceLibrary> voiceQuery(Set<Long> ids) {
        return Wrappers.<RightHandAiVoiceLibrary>lambdaQuery()
                .in(RightHandAiVoiceLibrary::getModelId, ids)
                .eq(RightHandAiVoiceLibrary::getStatus, "0")
                .eq(RightHandAiVoiceLibrary::getDelFlag, "0");
    }
}
