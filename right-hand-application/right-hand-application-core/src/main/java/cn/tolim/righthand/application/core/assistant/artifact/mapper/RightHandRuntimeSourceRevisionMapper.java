package cn.tolim.righthand.application.core.assistant.artifact.mapper;

import cn.tolim.righthand.application.core.assistant.artifact.domain.RightHandRuntimeSourceRevision;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface RightHandRuntimeSourceRevisionMapper extends BaseMapper<RightHandRuntimeSourceRevision> {
    @Select("""
            SELECT * FROM right_hand_runtime_source_revision
            WHERE user_id=#{userId} AND source_kind=#{sourceKind}
              AND source_object_id=#{sourceObjectId} AND source_revision=#{sourceRevision}
              AND content_hash=#{contentHash} AND del_flag='0' LIMIT 1
            """)
    RightHandRuntimeSourceRevision selectImmutable(
            @Param("userId") Long userId,
            @Param("sourceKind") String sourceKind,
            @Param("sourceObjectId") String sourceObjectId,
            @Param("sourceRevision") String sourceRevision,
            @Param("contentHash") String contentHash);

    @Select("""
            SELECT * FROM right_hand_runtime_source_revision
            WHERE id=#{sourceRevisionId} AND user_id=#{userId} AND del_flag='0' LIMIT 1
            """)
    RightHandRuntimeSourceRevision selectAuthorized(
            @Param("userId") Long userId, @Param("sourceRevisionId") Long sourceRevisionId);
}
