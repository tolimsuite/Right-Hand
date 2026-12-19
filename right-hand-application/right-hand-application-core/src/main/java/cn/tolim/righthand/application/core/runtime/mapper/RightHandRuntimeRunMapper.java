package cn.tolim.righthand.application.core.runtime.mapper;

import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface RightHandRuntimeRunMapper extends BaseMapper<RightHandRuntimeRun> {
    @Select("""
            SELECT id,user_id,session_id,project_id,workspace_id,plan_revision,status,del_flag
            FROM right_hand_runtime_run WHERE id=#{runId} AND user_id=#{userId} AND del_flag='0' LIMIT 1
            """)
    RightHandRuntimeRun selectConversationResultScope(@Param("runId") Long runId, @Param("userId") Long userId);
}
