package cn.tolim.righthand.application.core.orchestration;

import cn.tolim.righthand.application.core.orchestration.dto.ModelPoolBindingChangeRequest;
import cn.tolim.righthand.application.core.orchestration.dto.ModelPoolBindingQueryRequest;
import cn.tolim.righthand.application.core.orchestration.dto.RetireResourceRequest;
import cn.tolim.righthand.application.core.orchestration.vo.ModelPoolBindingChangeVO;
import cn.tolim.righthand.application.core.orchestration.vo.ModelPoolBindingSnapshotVO;
import cn.tolim.righthand.application.core.orchestration.vo.OrchestrationImpactVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModelFuncConfig;

public interface IAiOrchestrationService {
    void validateFunctionConfig(RightHandAiModelFuncConfig config);

    void prepareFunctionUpdate(RightHandAiModelFuncConfig config, String operator);

    void validateFunctionConfigsRemovable(Long[] ids);

    ModelPoolBindingSnapshotVO getModelPoolBindings(ModelPoolBindingQueryRequest request);

    ModelPoolBindingChangeVO bindModelsToPools(ModelPoolBindingChangeRequest request, String operator);

    ModelPoolBindingChangeVO unbindModelsFromPools(ModelPoolBindingChangeRequest request, String operator);

    OrchestrationImpactVO previewModelRetirement(Long modelId);

    OrchestrationImpactVO previewAgentRetirement(Long agentId);

    int deleteModelsIfUnreferenced(Long[] modelIds, String operator);

    int deleteAgentIfUnreferenced(Long agentId, String operator);

    void retireModel(Long modelId, RetireResourceRequest request, String operator);

    void retireAgent(Long agentId, RetireResourceRequest request, String operator);
}
