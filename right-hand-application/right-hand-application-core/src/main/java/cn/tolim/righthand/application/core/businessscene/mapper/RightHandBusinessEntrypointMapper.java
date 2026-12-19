package cn.tolim.righthand.application.core.businessscene.mapper;

import cn.tolim.righthand.application.core.businessscene.domain.RightHandBusinessEntrypoint;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.*;

public interface RightHandBusinessEntrypointMapper extends BaseMapper<RightHandBusinessEntrypoint> {
    @Select("SELECT func_code FROM right_hand_ai_model_func_config WHERE func_code=#{code} AND del_flag='0' FOR UPDATE")
    String lockScene(@Param("code") String code);

    @Update(
            "UPDATE sys_config SET config_value=#{value},update_by=#{actor},update_time=CURRENT_TIMESTAMP WHERE config_id=#{id} AND config_key=#{key}")
    int writeParameterValue(
            @Param("id") Long id, @Param("key") String key, @Param("value") String value, @Param("actor") String actor);
}
