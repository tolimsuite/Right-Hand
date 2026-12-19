package cn.tolim.righthand.application.core.platform.mapper;

import cn.tolim.righthand.application.core.platform.domain.RightHandUserOnboardingTour;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface UserOnboardingTourMapper extends BaseMapper<RightHandUserOnboardingTour> {
    @Select(
            "SELECT * FROM right_hand_user_onboarding_tour WHERE user_id = #{userId} AND tour_id = #{tourId} FOR UPDATE")
    RightHandUserOnboardingTour selectByUserIdAndTourIdForUpdate(
            @Param("userId") Long userId, @Param("tourId") String tourId);
}
