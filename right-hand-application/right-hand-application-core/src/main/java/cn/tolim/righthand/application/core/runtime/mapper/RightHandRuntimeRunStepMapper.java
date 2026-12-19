package cn.tolim.righthand.application.core.runtime.mapper;

import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface RightHandRuntimeRunStepMapper extends BaseMapper<RightHandRuntimeRunStep> {
    @org.apache.ibatis.annotations.Select("SELECT s.id AS stepId, "
            + "(a.scope_json::jsonb #>> '{tool,argumentsJson}') AS argumentsJson, "
            + "(a.scope_json::jsonb #>> '{tool,argumentsDigest}') AS argumentsDigest, "
            + "(a.scope_json::jsonb #>> '{tool,preparedPayloadJson}') AS preparedPayloadJson, "
            + "(a.scope_json::jsonb #>> '{tool,preparedPayloadDigest}') AS preparedPayloadDigest "
            + "FROM right_hand_runtime_run_step s JOIN right_hand_runtime_approval a ON a.id=s.approval_id "
            + "WHERE s.run_id=#{runId} AND a.run_id=s.run_id AND a.user_id=#{userId} "
            + "AND s.plan_revision < #{planRevision} AND a.plan_revision=s.plan_revision "
            + "AND s.tool_code=#{toolCode} AND s.step_kind='TOOL' "
            + "AND s.operation_kind='ASSISTANT_TOOL' AND s.status='SUCCEEDED' AND s.media_task_id IS NOT NULL "
            + "AND s.del_flag='0' AND a.del_flag='0' AND a.scope_kind='PLAN_EXECUTION' "
            + "AND a.status IN ('ACCEPTED','CONSUMED') "
            + "AND (a.scope_json::jsonb #>> '{tool,billable}')='true' "
            + "AND (a.scope_json::jsonb #>> '{plan,bindingVersion}')=#{contractVersion} "
            + "AND (a.scope_json::jsonb #>> '{tool,schemaDigest}')=#{schemaDigest} "
            + "ORDER BY s.id DESC LIMIT 101")
    java.util.List<java.util.Map<String, Object>> selectCompletedToolComparisons(
            @org.apache.ibatis.annotations.Param("runId") Long runId,
            @org.apache.ibatis.annotations.Param("userId") Long userId,
            @org.apache.ibatis.annotations.Param("planRevision") Long planRevision,
            @org.apache.ibatis.annotations.Param("toolCode") String toolCode,
            @org.apache.ibatis.annotations.Param("contractVersion") String contractVersion,
            @org.apache.ibatis.annotations.Param("schemaDigest") String schemaDigest);
}
