package cn.tolim.righthand.application.core.platform.mapper;

import cn.tolim.righthand.application.core.platform.domain.RightHandUserProfile;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandUserProfileVo;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;

public interface RightHandUserProfileMapper extends BaseMapper<RightHandUserProfile> {
    List<RightHandUserProfileVo> selectUserProfileVoList(RightHandUserProfileVo query);

    int deductBalance(
            @org.apache.ibatis.annotations.Param("userId") Long userId,
            @org.apache.ibatis.annotations.Param("amount") java.math.BigDecimal amount);

    int casDeltaUpdate(
            @org.apache.ibatis.annotations.Param("userId") Long userId,
            @org.apache.ibatis.annotations.Param("balanceDelta") java.math.BigDecimal balanceDelta,
            @org.apache.ibatis.annotations.Param("frozenDelta") java.math.BigDecimal frozenDelta,
            @org.apache.ibatis.annotations.Param("consumptionDelta") java.math.BigDecimal consumptionDelta,
            @org.apache.ibatis.annotations.Param("balanceMin") java.math.BigDecimal balanceMin,
            @org.apache.ibatis.annotations.Param("frozenMin") java.math.BigDecimal frozenMin,
            @org.apache.ibatis.annotations.Param("consumptionMin") java.math.BigDecimal consumptionMin);
}
