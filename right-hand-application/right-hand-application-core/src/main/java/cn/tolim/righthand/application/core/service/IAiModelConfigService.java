package cn.tolim.righthand.application.core.service;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;

public interface IAiModelConfigService {

    AiModelConfigVo selectByModelCode(String modelCode);

    default AiModelConfigVo selectByModelCode(String modelCode, String capabilityCode) {
        return selectByModelCode(modelCode);
    }

    default AiModelConfigVo selectForBusiness(String modelCode, String funcCode, String capabilityCode) {
        return selectByModelCode(modelCode, capabilityCode);
    }

    AiModelConfigVo selectByModelCodeForUser(String modelCode, Long userId);

    default AiModelConfigVo selectByModelCodeForUser(String modelCode, Long userId, String capabilityCode) {
        return selectByModelCodeForUser(modelCode, userId);
    }

    default AiModelConfigVo selectDedicatedTaskCredentials(Long modelId, String modelCode, Long revision) {
        return null;
    }

    default AiModelConfigVo selectTaskCredentials(Long modelId, String modelCode, Long userId) {
        return selectByModelCodeForUser(modelCode, userId);
    }

    default AiModelConfigVo selectTaskCredentials(
            Long modelId, String modelCode, Long userId, String capabilityCode, String bindingCode) {
        AiModelConfigVo credentials = selectTaskCredentials(modelId, modelCode, userId);
        if (credentials != null) credentials.setTaskQuerySuffix(null);
        return credentials;
    }

    AiModelConfigVo selectByCategoryWithHighestPriority(String category);

    AiModelConfigVo selectFallbackByCategoryAndLessPriority(String category, Integer currentPriority);

    AiModelConfigVo selectByModelId(Long modelId);

    AiModelConfigVo selectForAdminTest(Long modelId, String capabilityCode);

    default AiModelConfigVo selectByModelId(Long modelId, String capabilityCode) {
        return selectByModelId(modelId);
    }
}
