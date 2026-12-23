package cn.tolim.righthand.application.core.platform.mapper;

import cn.tolim.righthand.application.core.platform.domain.RightHandPromptLib;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Update;

public interface RightHandPromptLibMapper extends BaseMapper<RightHandPromptLib> {
    @Update("UPDATE right_hand_prompt_lib SET user_id=#{userId}, prompt_type=#{promptType}, prompt_name=#{promptName}, "
            + "prompt_content=#{promptContent}, prompt_content_en=#{promptContentEn,jdbcType=VARCHAR}, "
            + "cover_url=#{coverUrl,jdbcType=VARCHAR}, sort_order=#{sortOrder}, version=#{version,jdbcType=INTEGER}, "
            + "status=#{status}, del_flag=#{delFlag}, create_by=#{createBy}, "
            + "create_time=#{createTime,jdbcType=TIMESTAMP}, update_by=#{updateBy}, "
            + "update_time=#{updateTime,jdbcType=TIMESTAMP}, remark=#{remark,jdbcType=VARCHAR} "
            + "WHERE id=#{id} AND user_id=0")
    int updateOfficialPreset(RightHandPromptLib preset);
}
