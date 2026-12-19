package cn.tolim.righthand.application.core.platform.mapper;

import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaResult;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface RightHandMediaResultMapper extends BaseMapper<RightHandMediaResult> {

    @Insert("INSERT INTO right_hand_media_result "
            + "(task_id,result_index,media_type,origin_url,create_by,create_time,update_by,update_time) "
            + "VALUES (#{taskId},#{resultIndex},#{mediaType},#{originUrl},#{operator},NOW(),#{operator},NOW()) "
            + "ON CONFLICT (task_id, result_index) DO UPDATE SET media_type=EXCLUDED.media_type,origin_url=EXCLUDED.origin_url,"
            + "update_by=EXCLUDED.update_by,update_time=EXCLUDED.update_time")
    int upsertTaskResult(
            @Param("taskId") Long taskId,
            @Param("resultIndex") Integer resultIndex,
            @Param("mediaType") String mediaType,
            @Param("originUrl") String originUrl,
            @Param("operator") String operator);
}
