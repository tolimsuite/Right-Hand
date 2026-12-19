package cn.tolim.righthand.application.core.platform.service.impl;

import cn.tolim.righthand.application.core.platform.domain.RightHandPublishWhitelist;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandPublishUserVo;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandPublishWhitelistVo;
import cn.tolim.righthand.application.core.platform.mapper.RightHandPublishWhitelistMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandPublishWhitelistService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;

@Service
public class RightHandPublishWhitelistServiceImpl
        extends ServiceImpl<RightHandPublishWhitelistMapper, RightHandPublishWhitelist>
        implements IRightHandPublishWhitelistService {
    @Override
    public boolean existsByUserId(Long userId) {
        if (Objects.isNull(userId)) {
            return false;
        }
        return this.count(Wrappers.<RightHandPublishWhitelist>lambdaQuery()
                        .eq(RightHandPublishWhitelist::getUserId, userId))
                > 0;
    }

    @Override
    public List<RightHandPublishWhitelistVo> selectWhitelistVoList(String keyword) {
        return this.baseMapper.selectWhitelistVoList(keyword);
    }

    @Override
    public List<RightHandPublishUserVo> searchPublishUsers(String keyword) {
        return this.baseMapper.searchPublishUsers(keyword);
    }
}
