package cn.tolim.righthand.application.core.prompt.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandPromptLib;
import cn.tolim.righthand.application.core.platform.domain.dto.PromptLibDataDTO;
import cn.tolim.righthand.application.core.platform.domain.dto.PromptLibQueryDTO;
import cn.tolim.righthand.application.core.prompt.dto.PromptFileQueryRequest;
import cn.tolim.righthand.application.core.prompt.dto.PromptLibCreateRequest;
import cn.tolim.righthand.application.core.prompt.dto.PromptLibQueryRequest;
import cn.tolim.righthand.application.core.prompt.dto.PromptLibUpdateRequest;
import cn.tolim.righthand.application.core.prompt.vo.PromptFileContentVO;
import java.util.List;

public interface IPromptLibBusinessService {
    List<RightHandPromptLib> selectPromptList(PromptLibQueryRequest request, Long userId);

    RightHandPromptLib selectPromptDetail(Long id, Long userId);

    RightHandPromptLib createPrompt(PromptLibCreateRequest request, Long userId);

    RightHandPromptLib updatePrompt(PromptLibUpdateRequest request, Long userId);

    int deletePrompt(Long id, Long userId);

    PromptLibDataDTO getPromptLibData(PromptLibQueryDTO queryDTO);

    PromptFileContentVO getPromptFileContent(PromptFileQueryRequest request);
}
