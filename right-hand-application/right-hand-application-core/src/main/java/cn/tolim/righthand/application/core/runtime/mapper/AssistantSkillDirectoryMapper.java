package cn.tolim.righthand.application.core.runtime.mapper;

import cn.tolim.righthand.application.core.runtime.domain.AssistantSkillDirectoryEntry;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface AssistantSkillDirectoryMapper {
    List<cn.tolim.righthand.application.core.runtime.domain.AssistantModuleDirectoryEntry> selectModules();

    List<Long> selectActiveAgentVersions(@Param("moduleCode") String moduleCode);

    List<AssistantSkillDirectoryEntry> selectPage(
            @Param("agentVersionId") Long agentVersionId,
            @Param("userId") Long userId,
            @Param("keyword") String keyword,
            @Param("code") String code,
            @Param("scope") String scope,
            @Param("allowOwned") boolean allowOwned,
            @Param("offset") int offset,
            @Param("limit") int limit,
            @Param("codes") List<String> codes);
}
