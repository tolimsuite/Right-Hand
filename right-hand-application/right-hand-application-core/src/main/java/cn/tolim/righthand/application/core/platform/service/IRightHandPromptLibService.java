package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandPromptLib;
import cn.tolim.righthand.application.core.platform.domain.dto.SystemPromptUpdateRequest;
import cn.tolim.righthand.application.core.platform.domain.vo.PromptVersionCheckVO;
import cn.tolim.righthand.application.core.platform.domain.vo.PromptVersionItemVO;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandPromptLibService extends IService<RightHandPromptLib> {
    public RightHandPromptLib selectRightHandPromptLibById(Long id);

    public List<RightHandPromptLib> selectRightHandPromptLibList(RightHandPromptLib rightHandPromptLib);

    public int insertRightHandPromptLib(RightHandPromptLib rightHandPromptLib);

    public int updateRightHandPromptLib(RightHandPromptLib rightHandPromptLib);

    public int deleteRightHandPromptLibByIds(Long[] ids);

    public int deleteRightHandPromptLibById(Long id);

    List<RightHandPromptLib> selectSystemPromptList(String promptType);

    RightHandPromptLib updateSystemPrompt(SystemPromptUpdateRequest request);

    List<PromptVersionCheckVO> checkSystemPromptUpdate();

    List<PromptVersionItemVO> getPromptVersionsByRemark(String remark);

    RightHandPromptLib pullSystemPromptUpdate(String remark);
}
