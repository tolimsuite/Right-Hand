package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandConfig;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandConfigService extends IService<RightHandConfig> {
    public RightHandConfig selectRightHandConfigById(Long id);

    public List<RightHandConfig> selectRightHandConfigList(RightHandConfig rightHandConfig);

    public int insertRightHandConfig(RightHandConfig rightHandConfig);

    public int updateRightHandConfig(RightHandConfig rightHandConfig);

    public int deleteRightHandConfigByIds(Long[] ids);

    public int deleteRightHandConfigById(Long id);

    String getConfigValue(String category, String configKey);

    void upsertConfigValue(String category, String configName, String configValue);
}
