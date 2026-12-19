package cn.tolim.righthand.application.core.platform.mapper;

import cn.tolim.righthand.application.core.platform.domain.RightHandErrorLog;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;

public interface RightHandErrorLogMapper extends BaseMapper<RightHandErrorLog> {

    int upsertSample(
            @Param("providerCode") String providerCode,
            @Param("modelCode") String modelCode,
            @Param("httpStatus") Integer httpStatus,
            @Param("rawMessage") String rawMessage,
            @Param("matchedRuleId") Long matchedRuleId,
            @Param("matchedErrorCode") String matchedErrorCode,
            @Param("sampleHash") String sampleHash,
            @Param("taskId") String taskId);
}
