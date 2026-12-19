package cn.tolim.righthand.application.core.billing.mapper;

import cn.tolim.righthand.application.core.billing.domain.RightHandBillingAuthorizationReservation;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.Collection;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface RightHandBillingAuthorizationReservationMapper
        extends BaseMapper<RightHandBillingAuthorizationReservation> {

    @Select("SELECT * FROM right_hand_billing_authorization_reservation WHERE id = #{id} "
            + "AND del_flag = '0' FOR UPDATE")
    RightHandBillingAuthorizationReservation selectByIdForUpdate(@Param("id") Long id);

    @Select("SELECT * FROM right_hand_billing_authorization_reservation WHERE logical_call_key = #{logicalCallKey} "
            + "AND del_flag = '0' LIMIT 1")
    RightHandBillingAuthorizationReservation selectByLogicalCallKey(@Param("logicalCallKey") String logicalCallKey);

    @Select("SELECT * FROM right_hand_billing_authorization_reservation WHERE logical_call_key = #{logicalCallKey} "
            + "AND del_flag = '0' LIMIT 1 FOR UPDATE")
    RightHandBillingAuthorizationReservation selectByLogicalCallKeyForUpdate(
            @Param("logicalCallKey") String logicalCallKey);

    @Select("SELECT * FROM right_hand_billing_authorization_reservation WHERE media_task_id = #{mediaTaskId} "
            + "AND del_flag = '0' LIMIT 1")
    RightHandBillingAuthorizationReservation selectByMediaTaskId(@Param("mediaTaskId") Long mediaTaskId);

    List<Long> selectRecoverableMediaTaskIds(@Param("states") Collection<String> states, @Param("limit") int limit);
}
