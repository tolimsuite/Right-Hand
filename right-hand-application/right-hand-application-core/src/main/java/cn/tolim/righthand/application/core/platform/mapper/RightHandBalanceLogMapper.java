package cn.tolim.righthand.application.core.platform.mapper;

import cn.tolim.righthand.application.core.platform.domain.RightHandBalanceLog;
import cn.tolim.righthand.application.core.platform.domain.dto.BalanceConsumeAggDTO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface RightHandBalanceLogMapper extends BaseMapper<RightHandBalanceLog> {
    @Select("""
            SELECT
                related_id AS relatedId,
                MAX(id) AS lastId,
                MAX(create_time) AS createTime,
                SUM(after_balance - before_balance) AS changeAmount,
                SUM(CASE WHEN change_type = 'freeze' THEN -amount ELSE 0 END) AS frozenAmount,
                SUM(CASE WHEN change_type IN ('unfreeze','settle_refund','settle_unfreeze') THEN amount ELSE 0 END) AS refundAmount,
                SUM(CASE WHEN change_type = 'settle_extra' THEN -amount ELSE 0 END) AS extraAmount,
                (ARRAY_AGG(biz_type ORDER BY id) FILTER (WHERE biz_type IS NOT NULL))[1] AS bizType,
                (ARRAY_AGG(biz_name ORDER BY id) FILTER (WHERE biz_name IS NOT NULL))[1] AS bizName,
                MAX(NULLIF(model_code, '')) AS modelCode
            FROM right_hand_balance_log
            WHERE user_id = #{userId}
                AND del_flag = '0'
                AND related_id IS NOT NULL
                AND related_id <> ''
            GROUP BY related_id
            ORDER BY lastId DESC
            """)
    List<BalanceConsumeAggDTO> selectUserConsumeAgg(@Param("userId") Long userId);
}
