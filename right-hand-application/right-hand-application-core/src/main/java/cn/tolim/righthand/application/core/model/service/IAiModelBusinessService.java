package cn.tolim.righthand.application.core.model.service;

import cn.tolim.righthand.application.core.model.dto.AiModelListRequest;
import cn.tolim.righthand.application.core.model.vo.AiModelFuncGroupVO;
import cn.tolim.righthand.application.core.model.vo.AiModelVO;
import java.util.List;

public interface IAiModelBusinessService {
    List<AiModelVO> listAvailableModels(String modelType);

    List<AiModelVO> listAvailableModels(AiModelListRequest request);

    List<AiModelVO> listAvailableModelsByCodes(AiModelListRequest request, List<String> modelCodes);

    List<AiModelVO> listAvailableModelsByFuncCode(String funcCode);

    List<AiModelVO> listAvailableModelsByFuncCodes(List<String> funcCodes);

    List<AiModelFuncGroupVO> listAvailableModelsGroupedByFuncCodes(List<String> funcCodes);

    List<AiModelFuncGroupVO> listAvailableModelsGroupedByFuncCodes(
            List<String> funcCodes, Long projectId, Long episodeId, Long userId);
}
