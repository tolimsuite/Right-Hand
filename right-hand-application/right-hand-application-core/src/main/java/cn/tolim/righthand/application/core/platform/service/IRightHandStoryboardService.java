package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandStoryboardService extends IService<RightHandStoryboard> {
    public RightHandStoryboard selectRightHandStoryboardById(Long id);

    public List<RightHandStoryboard> selectRightHandStoryboardList(RightHandStoryboard rightHandStoryboard);

    public int insertRightHandStoryboard(RightHandStoryboard rightHandStoryboard);

    public int updateRightHandStoryboard(RightHandStoryboard rightHandStoryboard);

    public int deleteRightHandStoryboardByIds(Long[] ids);

    public int deleteRightHandStoryboardById(Long id);
}
