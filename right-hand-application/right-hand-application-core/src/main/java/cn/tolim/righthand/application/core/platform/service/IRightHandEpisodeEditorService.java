package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandEpisodeEditor;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandEpisodeEditorService extends IService<RightHandEpisodeEditor> {
    public RightHandEpisodeEditor selectRightHandEpisodeEditorById(Long id);

    public List<RightHandEpisodeEditor> selectRightHandEpisodeEditorList(RightHandEpisodeEditor rightHandEpisodeEditor);

    public int insertRightHandEpisodeEditor(RightHandEpisodeEditor rightHandEpisodeEditor);

    public int updateRightHandEpisodeEditor(RightHandEpisodeEditor rightHandEpisodeEditor);

    public int deleteRightHandEpisodeEditorByIds(Long[] ids);

    public int deleteRightHandEpisodeEditorById(Long id);
}
