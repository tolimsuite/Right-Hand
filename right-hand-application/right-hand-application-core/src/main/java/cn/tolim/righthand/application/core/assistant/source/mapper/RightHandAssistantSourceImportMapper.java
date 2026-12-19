package cn.tolim.righthand.application.core.assistant.source.mapper;

import cn.tolim.righthand.application.core.assistant.source.domain.RightHandAssistantSourceImport;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.Date;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface RightHandAssistantSourceImportMapper extends BaseMapper<RightHandAssistantSourceImport> {
    RightHandAssistantSourceImport selectOwnedByIdForUpdate(
            @Param("id") Long id, @Param("userId") Long userId, @Param("sessionId") Long sessionId);

    List<Long> selectRecoverableIds(@Param("now") Date now, @Param("limit") int limit);

    int claim(
            @Param("id") Long id,
            @Param("expectedStateRevision") Long expectedStateRevision,
            @Param("expectedStatus") String expectedStatus,
            @Param("targetStatus") String targetStatus,
            @Param("owner") String owner,
            @Param("leaseUntil") Date leaseUntil,
            @Param("now") Date now,
            @Param("operator") String operator);
}
