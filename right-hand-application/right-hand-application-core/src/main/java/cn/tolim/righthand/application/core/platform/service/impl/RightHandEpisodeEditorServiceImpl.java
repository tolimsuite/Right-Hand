package cn.tolim.righthand.application.core.platform.service.impl;

import cn.tolim.righthand.application.core.platform.domain.RightHandEpisodeEditor;
import cn.tolim.righthand.application.core.platform.mapper.RightHandEpisodeEditorMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandEpisodeEditorService;
import cn.tolim.righthand.communal.utils.DateUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class RightHandEpisodeEditorServiceImpl extends ServiceImpl<RightHandEpisodeEditorMapper, RightHandEpisodeEditor>
        implements IRightHandEpisodeEditorService {
    @Autowired
    private RightHandEpisodeEditorMapper rightHandEpisodeEditorMapper;

    @Override
    public RightHandEpisodeEditor selectRightHandEpisodeEditorById(Long id) {
        return this.getById(id);
    }

    @Override
    public List<RightHandEpisodeEditor> selectRightHandEpisodeEditorList(
            RightHandEpisodeEditor rightHandEpisodeEditor) {
        LambdaQueryWrapper<RightHandEpisodeEditor> wrapper = Wrappers.lambdaQuery();
        if (rightHandEpisodeEditor != null) {
            if (rightHandEpisodeEditor.getProjectId() != null) {
                wrapper.eq(RightHandEpisodeEditor::getProjectId, rightHandEpisodeEditor.getProjectId());
            }
            if (rightHandEpisodeEditor.getEpisodeId() != null) {
                wrapper.eq(RightHandEpisodeEditor::getEpisodeId, rightHandEpisodeEditor.getEpisodeId());
            }
            if (rightHandEpisodeEditor.getUserId() != null) {
                wrapper.eq(RightHandEpisodeEditor::getUserId, rightHandEpisodeEditor.getUserId());
            }
            if (rightHandEpisodeEditor.getExportStatus() != null) {
                wrapper.eq(RightHandEpisodeEditor::getExportStatus, rightHandEpisodeEditor.getExportStatus());
            }
        }
        wrapper.orderByDesc(RightHandEpisodeEditor::getId);
        return this.list(wrapper);
    }

    @Override
    public int insertRightHandEpisodeEditor(RightHandEpisodeEditor rightHandEpisodeEditor) {
        rightHandEpisodeEditor.setCreateTime(DateUtils.getNowDate());
        return this.save(rightHandEpisodeEditor) ? 1 : 0;
    }

    @Override
    public int updateRightHandEpisodeEditor(RightHandEpisodeEditor rightHandEpisodeEditor) {
        rightHandEpisodeEditor.setUpdateTime(DateUtils.getNowDate());
        return this.updateById(rightHandEpisodeEditor) ? 1 : 0;
    }

    @Override
    public int deleteRightHandEpisodeEditorByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        return this.removeByIds(Arrays.asList(ids)) ? 1 : 0;
    }

    @Override
    public int deleteRightHandEpisodeEditorById(Long id) {
        if (id == null) {
            return 0;
        }
        return this.removeById(id) ? 1 : 0;
    }
}
