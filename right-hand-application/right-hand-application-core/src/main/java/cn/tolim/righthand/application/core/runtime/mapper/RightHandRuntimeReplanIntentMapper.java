package cn.tolim.righthand.application.core.runtime.mapper;

import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeReplanIntent;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;

public interface RightHandRuntimeReplanIntentMapper extends BaseMapper<RightHandRuntimeReplanIntent> {
    RightHandRuntimeReplanIntent selectActiveByRunIdForUpdate(@Param("runId") Long runId);

    RightHandRuntimeReplanIntent selectByCommandIdForUpdate(@Param("commandId") Long commandId);
}
