package cn.tolim.righthand.application.core.assistant.artifact.mapper;

import cn.tolim.righthand.application.core.assistant.artifact.domain.RightHandRuntimeArtifactChunk;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface RightHandRuntimeArtifactChunkMapper extends BaseMapper<RightHandRuntimeArtifactChunk> {
    @Select("""
            SELECT c.* FROM right_hand_runtime_artifact_chunk c
            JOIN right_hand_runtime_artifact a ON a.id=c.artifact_id AND a.del_flag='0'
            JOIN right_hand_runtime_run r ON r.id=a.producer_run_id AND r.del_flag='0'
            WHERE c.artifact_id=#{artifactId} AND c.status='ACTIVE' AND r.user_id=#{userId}
              AND c.chunk_index > #{afterChunkIndex}
            ORDER BY c.chunk_index ASC LIMIT #{limit}
            """)
    List<RightHandRuntimeArtifactChunk> selectAuthorizedPage(
            @Param("userId") Long userId,
            @Param("artifactId") Long artifactId,
            @Param("afterChunkIndex") int afterChunkIndex,
            @Param("limit") int limit);

    @Select("""
            SELECT COUNT(*) FROM right_hand_runtime_artifact_chunk c
            JOIN right_hand_runtime_artifact a ON a.id=c.artifact_id AND a.del_flag='0'
            JOIN right_hand_runtime_run r ON r.id=a.producer_run_id AND r.del_flag='0'
            WHERE c.artifact_id=#{artifactId} AND c.status='ACTIVE' AND r.user_id=#{userId}
            """)
    int countAuthorized(@Param("userId") Long userId, @Param("artifactId") Long artifactId);

    @Select("""
            SELECT COALESCE(SUM(c.char_count),0) FROM right_hand_runtime_artifact_chunk c
            JOIN right_hand_runtime_artifact a ON a.id=c.artifact_id AND a.del_flag='0'
            JOIN right_hand_runtime_run r ON r.id=a.producer_run_id AND r.del_flag='0'
            WHERE c.artifact_id=#{artifactId} AND c.status='ACTIVE' AND r.user_id=#{userId}
            """)
    int sumAuthorizedCharCount(@Param("userId") Long userId, @Param("artifactId") Long artifactId);

    @Select("""
            SELECT COALESCE(SUM(c.word_count),0) FROM right_hand_runtime_artifact_chunk c
            JOIN right_hand_runtime_artifact a ON a.id=c.artifact_id AND a.del_flag='0'
            JOIN right_hand_runtime_run r ON r.id=a.producer_run_id AND r.del_flag='0'
            WHERE c.artifact_id=#{artifactId} AND c.status='ACTIVE' AND r.user_id=#{userId}
            """)
    int sumAuthorizedWordCount(@Param("userId") Long userId, @Param("artifactId") Long artifactId);

    @Select("""
            SELECT * FROM right_hand_runtime_artifact_chunk
            WHERE artifact_id=#{artifactId} AND status='ACTIVE'
            ORDER BY chunk_index ASC
            """)
    List<RightHandRuntimeArtifactChunk> selectAllActive(@Param("artifactId") Long artifactId);

    @Select(
            "SELECT COUNT(*) FROM right_hand_runtime_artifact_chunk WHERE artifact_id=#{artifactId} AND status='ACTIVE'")
    int countActive(@Param("artifactId") Long artifactId);

    @Select("""
            SELECT * FROM right_hand_runtime_artifact_chunk
            WHERE artifact_id=#{artifactId} AND chunk_index=#{chunkIndex} AND status='ACTIVE'
            LIMIT 1
            """)
    RightHandRuntimeArtifactChunk selectActive(
            @Param("artifactId") Long artifactId, @Param("chunkIndex") int chunkIndex);

    @Select("""
            SELECT * FROM right_hand_runtime_artifact_chunk
            WHERE artifact_id=#{artifactId} AND status='ACTIVE'
            ORDER BY chunk_index DESC LIMIT 1
            """)
    RightHandRuntimeArtifactChunk selectLastActive(@Param("artifactId") Long artifactId);
}
