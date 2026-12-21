package cn.tolim.righthand.application.core.orchestration;

import cn.tolim.righthand.application.core.agent.IRightHandAgentService;
import cn.tolim.righthand.application.core.model.service.IAiModelBusinessService;
import cn.tolim.righthand.application.core.orchestration.dto.ModelPoolBindingChangeRequest;
import cn.tolim.righthand.application.core.platform.domain.RightHandAgent;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModelFuncConfig;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenAgentPool;
import cn.tolim.righthand.application.core.platform.domain.RightHandProjectGenConfig;
import cn.tolim.righthand.application.core.platform.mapper.RightHandProjectGenConfigMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelFuncConfigService;
import cn.tolim.righthand.application.core.platform.service.IRightHandGenAgentPoolService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class ModelPoolRemovalPreviewService {
    private final IRightHandAiModelFuncConfigService functions;
    private final ModelPoolReferenceCodes referenceCodes;
    private final IRightHandAgentService agents;
    private final IRightHandGenAgentPoolService matrix;
    private final RightHandProjectGenConfigMapper projects;
    private final IAiModelBusinessService availableModels;

    @Data
    public static class Preview {
        private Long poolId;
        private String poolName;
        private long agentCount;
        private long matrixCount;
        private long projectCount;
        private List<Replacement> replacements = List.of();
    }

    public record Replacement(String value, String label) {}

    public List<Preview> preview(ModelPoolBindingChangeRequest request) {
        if (request == null
                || request.getModelIds() == null
                || request.getPoolIds() == null
                || request.getModelIds().isEmpty()
                || request.getPoolIds().isEmpty()
                || request.getModelIds().size() > 1000
                || request.getPoolIds().size() > 100) {
            log.info(Messages.get("log.application_core.orchestration.model_pool_removal_preview_service.1"));
            throw new ServiceException(
                    Messages.get("error.application_core.orchestration.model_pool_removal_preview_service.1"));
        }
        List<Preview> result = new ArrayList<>();
        for (RightHandAiModelFuncConfig pool : functions.list(Wrappers.<RightHandAiModelFuncConfig>lambdaQuery()
                .select(
                        RightHandAiModelFuncConfig::getId,
                        RightHandAiModelFuncConfig::getFuncCode,
                        RightHandAiModelFuncConfig::getFuncName,
                        RightHandAiModelFuncConfig::getModelType,
                        RightHandAiModelFuncConfig::getModelIds)
                .in(RightHandAiModelFuncConfig::getId, request.getPoolIds())
                .eq(RightHandAiModelFuncConfig::getDelFlag, "0"))) {
            List<Long> ids = pool.getModelIds() == null ? List.of() : JSON.parseArray(pool.getModelIds(), Long.class);
            List<Long> removed =
                    ids.stream().filter(request.getModelIds()::contains).toList();
            Preview row = new Preview();
            row.setPoolId(pool.getId());
            row.setPoolName(pool.getFuncName());
            if (!removed.isEmpty()) {
                List<String> codes = referenceCodes.resolve(removed);
                if (!codes.isEmpty()) {
                    row.setAgentCount(agents.count(Wrappers.<RightHandAgent>lambdaQuery()
                            .eq(RightHandAgent::getBizCategoryCode, pool.getFuncCode())
                            .in(RightHandAgent::getModelCode, codes)
                            .eq(RightHandAgent::getDelFlag, "0")));
                    row.setMatrixCount(matrix.count(Wrappers.<RightHandGenAgentPool>lambdaQuery()
                            .eq(RightHandGenAgentPool::getBizCategoryCode, pool.getFuncCode())
                            .in(RightHandGenAgentPool::getModelCode, codes)
                            .eq(RightHandGenAgentPool::getDelFlag, "0")));
                    row.setProjectCount(projects.selectCount(Wrappers.<RightHandProjectGenConfig>lambdaQuery()
                            .eq(RightHandProjectGenConfig::getSceneCode, pool.getFuncCode())
                            .in(RightHandProjectGenConfig::getModelCode, codes)
                            .eq(RightHandProjectGenConfig::getDelFlag, "0")));
                }
            }
            if ("text".equals(pool.getModelType())
                    && row.getAgentCount() + row.getMatrixCount() + row.getProjectCount() > 0)
                row.setReplacements(availableModels.listAvailableModelsByFuncCode(pool.getFuncCode()).stream()
                        .filter(m -> !removed.contains(m.getId()))
                        .map(m -> new Replacement(m.getModelCode(), m.getModelName()))
                        .toList());
            result.add(row);
        }
        return result;
    }
}
