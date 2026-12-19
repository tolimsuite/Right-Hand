package cn.tolim.righthand.application.core.platform.mapper;

import cn.tolim.righthand.application.core.platform.domain.RightHandPublishWhitelist;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandPublishUserVo;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandPublishWhitelistVo;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface RightHandPublishWhitelistMapper extends BaseMapper<RightHandPublishWhitelist> {
    List<RightHandPublishWhitelistVo> selectWhitelistVoList(@Param("keyword") String keyword);

    List<RightHandPublishUserVo> searchPublishUsers(@Param("keyword") String keyword);
}
