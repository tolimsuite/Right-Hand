package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandRealModelGroupVo;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandAiModelService extends IService<RightHandAiModel> {
    public RightHandAiModel selectRightHandAiModelById(Long id);

    public List<RightHandAiModel> selectRightHandAiModelList(RightHandAiModel rightHandAiModel);

    public int insertRightHandAiModel(RightHandAiModel rightHandAiModel);

    public int updateRightHandAiModel(RightHandAiModel rightHandAiModel);

    public int deleteRightHandAiModelByIds(Long[] ids);

    public int deleteRightHandAiModelById(Long id);

    List<RightHandRealModelGroupVo> selectRealModelOverview(String keyword);
}
