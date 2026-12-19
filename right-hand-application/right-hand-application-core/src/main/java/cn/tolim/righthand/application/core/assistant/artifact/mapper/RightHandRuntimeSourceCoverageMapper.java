package cn.tolim.righthand.application.core.assistant.artifact.mapper;

import cn.tolim.righthand.application.core.assistant.artifact.domain.RightHandRuntimeSourceCoverage;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface RightHandRuntimeSourceCoverageMapper extends BaseMapper<RightHandRuntimeSourceCoverage> {
    @Select("""
            SELECT * FROM right_hand_runtime_source_coverage
            WHERE run_id=#{runId} AND source_revision_id=#{sourceRevisionId}
              AND chunk_index=#{chunkIndex} AND purpose=#{purpose} AND del_flag='0'
            LIMIT 1 FOR UPDATE
            """)
    RightHandRuntimeSourceCoverage selectForUpdate(
            @Param("runId") Long runId,
            @Param("sourceRevisionId") Long sourceRevisionId,
            @Param("chunkIndex") Integer chunkIndex,
            @Param("purpose") String purpose);

    @Select("""
            SELECT c.* FROM right_hand_runtime_source_coverage c
            JOIN right_hand_runtime_run r ON r.id=c.run_id AND r.del_flag='0'
            JOIN right_hand_runtime_source_revision s ON s.id=c.source_revision_id AND s.del_flag='0'
            WHERE c.run_id=#{runId} AND c.source_revision_id=#{sourceRevisionId}
              AND c.del_flag='0' AND r.user_id=#{userId} AND s.user_id=#{userId}
              AND (#{cursor} IS NULL OR c.id < #{cursor})
            ORDER BY c.id DESC LIMIT #{limit}
            """)
    List<RightHandRuntimeSourceCoverage> selectAuthorizedPage(
            @Param("userId") Long userId,
            @Param("runId") Long runId,
            @Param("sourceRevisionId") Long sourceRevisionId,
            @Param("cursor") Long cursor,
            @Param("limit") int limit);

    @Select("""
            SELECT COUNT(DISTINCT c.chunk_index) FROM right_hand_runtime_source_coverage c
            JOIN right_hand_runtime_run r ON r.id=c.run_id AND r.del_flag='0'
            JOIN right_hand_runtime_source_revision s ON s.id=c.source_revision_id AND s.del_flag='0'
            WHERE c.run_id=#{runId} AND c.source_revision_id=#{sourceRevisionId}
              AND c.del_flag='0' AND c.status='ACTIVE'
              AND c.coverage_status IN ('READ','USED')
              AND r.user_id=#{userId} AND s.user_id=#{userId}
            """)
    int countAuthorizedCovered(
            @Param("userId") Long userId, @Param("runId") Long runId, @Param("sourceRevisionId") Long sourceRevisionId);
}
