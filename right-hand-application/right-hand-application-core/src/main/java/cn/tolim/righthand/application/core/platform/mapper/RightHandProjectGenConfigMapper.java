package cn.tolim.righthand.application.core.platform.mapper;

import cn.tolim.righthand.application.core.platform.domain.RightHandProjectGenConfig;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;

public interface RightHandProjectGenConfigMapper extends BaseMapper<RightHandProjectGenConfig> {
    int upsertByUniqueKey(@Param("config") RightHandProjectGenConfig config);
}
