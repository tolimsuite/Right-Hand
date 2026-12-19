package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandUserAiConfig;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandUserAiConfigService extends IService<RightHandUserAiConfig> {
    public RightHandUserAiConfig selectRightHandUserAiConfigById(Long id);

    public List<RightHandUserAiConfig> selectRightHandUserAiConfigList(RightHandUserAiConfig rightHandUserAiConfig);

    public int insertRightHandUserAiConfig(RightHandUserAiConfig rightHandUserAiConfig);

    public int updateRightHandUserAiConfig(RightHandUserAiConfig rightHandUserAiConfig);

    public int deleteRightHandUserAiConfigByIds(Long[] ids);

    public int deleteRightHandUserAiConfigById(Long id);
}
