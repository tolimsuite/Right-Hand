package cn.tolim.righthand.application.core.skill.mapper;

import cn.tolim.righthand.application.core.skill.domain.RightHandSkillRun;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface RightHandSkillRunMapper extends BaseMapper<RightHandSkillRun> {

    @Select("SELECT * FROM right_hand_skill_run WHERE user_id = #{userId} "
            + "AND invoke_source = 'ASSISTANT_RUNTIME' AND del_flag = '0' "
            + "AND pg_input_is_valid(input_json, 'jsonb') "
            + "AND CAST(input_json::jsonb #>> '{assistantBudgetEnvelope,assistantRuntimeRunId}' AS BIGINT) = #{assistantRuntimeRunId} "
            + "AND CAST(input_json::jsonb #>> '{assistantBudgetEnvelope,assistantParentStepId}' AS BIGINT) = #{assistantParentStepId} "
            + "AND (input_json::jsonb #>> '{assistantBudgetEnvelope,assistantOuterStableStepKey}') = #{assistantOuterStableStepKey} "
            + "AND CAST(input_json::jsonb #>> '{assistantBudgetEnvelope,assistantAttemptNo}' AS BIGINT) = #{assistantAttemptNo} "
            + "ORDER BY id DESC LIMIT 2")
    List<RightHandSkillRun> selectByAssistantIdentity(
            @Param("assistantRuntimeRunId") Long assistantRuntimeRunId,
            @Param("assistantParentStepId") Long assistantParentStepId,
            @Param("assistantOuterStableStepKey") String assistantOuterStableStepKey,
            @Param("assistantAttemptNo") Integer assistantAttemptNo,
            @Param("userId") Long userId);
}
