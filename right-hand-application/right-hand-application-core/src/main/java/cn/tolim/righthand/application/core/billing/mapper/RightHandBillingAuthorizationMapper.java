package cn.tolim.righthand.application.core.billing.mapper;

import cn.tolim.righthand.application.core.billing.domain.RightHandBillingAuthorization;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface RightHandBillingAuthorizationMapper extends BaseMapper<RightHandBillingAuthorization> {

    @Select("SELECT * FROM right_hand_billing_authorization WHERE id = #{id} AND del_flag = '0' FOR UPDATE")
    RightHandBillingAuthorization selectByIdForUpdate(@Param("id") Long id);

    @Select("SELECT * FROM right_hand_billing_authorization WHERE runtime_run_id = #{runtimeRunId} "
            + "AND del_flag = '0' LIMIT 1")
    RightHandBillingAuthorization selectByRuntimeRunId(@Param("runtimeRunId") Long runtimeRunId);

    @Select("SELECT * FROM right_hand_billing_authorization WHERE runtime_run_id = #{runtimeRunId} "
            + "AND del_flag = '0' LIMIT 1 FOR UPDATE")
    RightHandBillingAuthorization selectByRuntimeRunIdForUpdate(@Param("runtimeRunId") Long runtimeRunId);
}
