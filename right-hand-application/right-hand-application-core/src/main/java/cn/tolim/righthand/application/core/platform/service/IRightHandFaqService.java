package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandFaq;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandFaqService extends IService<RightHandFaq> {
    RightHandFaq selectRightHandFaqById(Long id);

    List<RightHandFaq> selectRightHandFaqList(RightHandFaq rightHandFaq);

    int insertRightHandFaq(RightHandFaq rightHandFaq);

    int updateRightHandFaq(RightHandFaq rightHandFaq);

    int deleteRightHandFaqByIds(Long[] ids);

    int deleteRightHandFaqById(Long id);
}
