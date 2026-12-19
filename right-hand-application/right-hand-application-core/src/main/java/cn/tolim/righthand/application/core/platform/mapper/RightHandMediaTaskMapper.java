package cn.tolim.righthand.application.core.platform.mapper;

import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.Date;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface RightHandMediaTaskMapper extends BaseMapper<RightHandMediaTask> {

    List<RightHandMediaTask> selectTasksForCompensation(
            @Param("status") String status,
            @Param("updateBefore") Date updateBefore,
            @Param("maxRetry") Integer maxRetry,
            @Param("limit") Integer limit);

    @Select("""
            SELECT t.id, t.status, t.model_name, t.billing_snapshot_json, t.terminal_time, t.update_time
            FROM right_hand_media_task t
            LEFT JOIN right_hand_ai_model m ON m.id = CAST((CASE WHEN pg_input_is_valid(t.billing_snapshot_json,'jsonb') THEN t.billing_snapshot_json::jsonb ELSE '{}'::jsonb END) ->> 'modelId' AS BIGINT)
            LEFT JOIN right_hand_provider_cost_ledger l ON l.task_id = t.id AND l.entry_type = 'COST'
            WHERE t.status IN ('SUCCEEDED', 'FAILED') AND t.update_time > #{initialTime}
              AND COALESCE(t.terminal_time, t.update_time) > #{initialTime}
              AND pg_input_is_valid(t.billing_snapshot_json,'jsonb') AND l.id IS NULL
              AND COALESCE(
                  CAST(NULLIF((CASE WHEN pg_input_is_valid(t.provider_route_snapshot_json,'jsonb') THEN t.provider_route_snapshot_json::jsonb ELSE '{}'::jsonb END) ->> 'officialRelayProviderId', 'null') AS BIGINT),
                  CAST(NULLIF((CASE WHEN pg_input_is_valid(t.provider_route_snapshot_json,'jsonb') THEN t.provider_route_snapshot_json::jsonb ELSE '{}'::jsonb END) ->> 'providerId', 'null') AS BIGINT), m.provider_id
              ) = #{providerId}
            ORDER BY t.update_time ASC, t.id ASC LIMIT #{limit}
            """)
    List<RightHandMediaTask> selectUnledgeredProviderCosts(
            @Param("providerId") Long providerId,
            @Param("initialTime") Date initialTime,
            @Param("limit") Integer limit);

    @Select("SELECT id FROM right_hand_media_task WHERE biz_task_id = #{stepId} "
            + "AND biz_task_type = #{bizTaskType} LIMIT 2 FOR UPDATE")
    List<Long> selectAssistantEntryStepForUpdate(
            @Param("bizTaskType") String bizTaskType, @Param("stepId") Long stepId);

    @Select("SELECT id FROM right_hand_media_task WHERE idempotency_key = #{logicalCallKey} LIMIT 2 FOR UPDATE")
    List<Long> selectAssistantEntryCallForUpdate(@Param("logicalCallKey") String logicalCallKey);

    @Select("SELECT id FROM right_hand_media_task WHERE billing_trace_id = #{billingTraceId} LIMIT 2")
    List<Long> selectAssistantEntryTrace(@Param("billingTraceId") String billingTraceId);

    @Select("SELECT * FROM right_hand_media_task WHERE user_id = #{userId} "
            + "AND biz_task_type = #{bizTaskType} AND biz_task_id = #{bizTaskId} "
            + "AND idempotency_key = #{logicalCallKey} LIMIT 1 FOR UPDATE")
    RightHandMediaTask selectByAssistantOperationForUpdate(
            @Param("userId") Long userId,
            @Param("bizTaskType") String bizTaskType,
            @Param("bizTaskId") Long bizTaskId,
            @Param("logicalCallKey") String logicalCallKey);
}
