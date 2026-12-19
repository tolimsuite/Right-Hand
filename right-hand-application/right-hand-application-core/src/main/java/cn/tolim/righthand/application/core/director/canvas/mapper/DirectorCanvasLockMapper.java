package cn.tolim.righthand.application.core.director.canvas.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface DirectorCanvasLockMapper {
    @Select("SELECT id FROM right_hand_project_member WHERE project_id=#{project} AND user_id=#{user} FOR UPDATE")
    Long member(@Param("project") Long projectId, @Param("user") Long userId);
}
