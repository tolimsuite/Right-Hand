package cn.tolim.righthand.application.core.director.mapper;

import cn.tolim.righthand.application.core.director.domain.DirectorEntities.Camera;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface DirectorCameraMapper extends BaseMapper<Camera> {
    @Select(
            "SELECT id,scene_id,camera_key,control_fence,owner_room_id,owner_room_epoch,owner_expires_at,deleted,locked,create_by,update_by,create_time,update_time FROM right_hand_director_camera WHERE id=#{id} FOR UPDATE")
    Camera lock(@Param("id") Long id);
}
