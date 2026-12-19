package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandNotice;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandNoticeService extends IService<RightHandNotice> {
    RightHandNotice selectRightHandNoticeById(Long id);

    List<RightHandNotice> selectRightHandNoticeList(RightHandNotice rightHandNotice);

    int insertRightHandNotice(RightHandNotice rightHandNotice);

    int updateRightHandNotice(RightHandNotice rightHandNotice);

    int deleteRightHandNoticeByIds(Long[] ids);

    int deleteRightHandNoticeById(Long id);
}
