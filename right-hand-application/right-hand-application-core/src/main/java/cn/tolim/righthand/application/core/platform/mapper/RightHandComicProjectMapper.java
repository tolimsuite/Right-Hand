package cn.tolim.righthand.application.core.platform.mapper;

import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandPublicProjectVo;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandPublishItemVo;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface RightHandComicProjectMapper extends BaseMapper<RightHandComicProject> {
    List<RightHandPublishItemVo> selectPublishItemVoList(
            @Param("publishState") String publishState,
            @Param("projectName") String projectName,
            @Param("projectType") String projectType,
            @Param("keyword") String keyword);

    List<RightHandPublicProjectVo> selectPublicProjectVoList(
            @Param("projectName") String projectName, @Param("projectType") String projectType);
}
