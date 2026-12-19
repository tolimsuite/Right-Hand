package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandPublishWhitelist;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandPublishUserVo;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandPublishWhitelistVo;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandPublishWhitelistService extends IService<RightHandPublishWhitelist> {
    boolean existsByUserId(Long userId);

    List<RightHandPublishWhitelistVo> selectWhitelistVoList(String keyword);

    List<RightHandPublishUserVo> searchPublishUsers(String keyword);
}
