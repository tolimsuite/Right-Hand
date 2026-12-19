package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandGenAgentPool;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandGenAgentPoolService extends IService<RightHandGenAgentPool> {
    RightHandGenAgentPool selectRightHandGenAgentPoolById(Long id);

    List<RightHandGenAgentPool> selectRightHandGenAgentPoolList(RightHandGenAgentPool query);

    int insertRightHandGenAgentPool(RightHandGenAgentPool entity);

    int updateRightHandGenAgentPool(RightHandGenAgentPool entity);

    int deleteRightHandGenAgentPoolByIds(Long[] ids);
}
