package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandAiModelFuncConfig;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandAiModelFuncConfigService extends IService<RightHandAiModelFuncConfig> {
    public RightHandAiModelFuncConfig selectRightHandAiModelFuncConfigById(Long id);

    public List<RightHandAiModelFuncConfig> selectRightHandAiModelFuncConfigList(
            RightHandAiModelFuncConfig rightHandAiModelFuncConfig);

    public int insertRightHandAiModelFuncConfig(RightHandAiModelFuncConfig rightHandAiModelFuncConfig);

    public int updateRightHandAiModelFuncConfig(RightHandAiModelFuncConfig rightHandAiModelFuncConfig);

    public int deleteRightHandAiModelFuncConfigByIds(Long[] ids);

    public int deleteRightHandAiModelFuncConfigById(Long id);
}
