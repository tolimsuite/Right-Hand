package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandAiProviderService extends IService<RightHandAiProvider> {
    public RightHandAiProvider selectRightHandAiProviderById(Long id);

    public List<RightHandAiProvider> selectRightHandAiProviderList(RightHandAiProvider rightHandAiProvider);

    public int insertRightHandAiProvider(RightHandAiProvider rightHandAiProvider);

    public int updateRightHandAiProvider(RightHandAiProvider rightHandAiProvider);

    public int updateRightHandAiProviderStatus(Long id, String status, String updateBy);

    public int deleteRightHandAiProviderByIds(Long[] ids);

    public int deleteRightHandAiProviderById(Long id);
}
