package cn.tolim.righthand.application.core.assistant.source.mapper;

import cn.tolim.righthand.application.core.assistant.source.domain.RightHandAssistantSourceImportPart;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface RightHandAssistantSourceImportPartMapper extends BaseMapper<RightHandAssistantSourceImportPart> {
    List<RightHandAssistantSourceImportPart> selectByImportIdForUpdate(@Param("importId") Long importId);

    List<RightHandAssistantSourceImportPart> selectRequestedForUpdate(
            @Param("importId") Long importId, @Param("partIndexes") Collection<Integer> partIndexes);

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
