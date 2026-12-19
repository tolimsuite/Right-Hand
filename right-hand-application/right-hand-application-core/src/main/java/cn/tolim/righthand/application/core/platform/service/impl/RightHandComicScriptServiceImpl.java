package cn.tolim.righthand.application.core.platform.service.impl;

import cn.tolim.righthand.application.core.platform.domain.RightHandComicScript;
import cn.tolim.righthand.application.core.platform.mapper.RightHandComicScriptMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicScriptService;
import cn.tolim.righthand.communal.utils.DateUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class RightHandComicScriptServiceImpl extends ServiceImpl<RightHandComicScriptMapper, RightHandComicScript>
        implements IRightHandComicScriptService {
    @Autowired
    private RightHandComicScriptMapper rightHandComicScriptMapper;

    @Override
    public RightHandComicScript selectRightHandComicScriptById(Long id) {
        return this.getById(id);
    }

    @Override
    public List<RightHandComicScript> selectRightHandComicScriptList(RightHandComicScript rightHandComicScript) {
        LambdaQueryWrapper<RightHandComicScript> wrapper = Wrappers.lambdaQuery();
        if (rightHandComicScript != null) {
            if (rightHandComicScript.getProjectId() != null) {
                wrapper.eq(RightHandComicScript::getProjectId, rightHandComicScript.getProjectId());
            }
            if (rightHandComicScript.getEpisodeId() != null) {
                wrapper.eq(RightHandComicScript::getEpisodeId, rightHandComicScript.getEpisodeId());
            }
            if (rightHandComicScript.getUserId() != null) {
                wrapper.eq(RightHandComicScript::getUserId, rightHandComicScript.getUserId());
            }
            if (rightHandComicScript.getIsExtracted() != null) {
                wrapper.eq(RightHandComicScript::getIsExtracted, rightHandComicScript.getIsExtracted());
            }
            if (rightHandComicScript.getComicVersion() != null) {
                wrapper.eq(RightHandComicScript::getComicVersion, rightHandComicScript.getComicVersion());
            }
            if (rightHandComicScript.getStatus() != null) {
                wrapper.eq(RightHandComicScript::getStatus, rightHandComicScript.getStatus());
            }
        }
        wrapper.orderByDesc(RightHandComicScript::getId);
        return this.list(wrapper);
    }

    @Override
    public int insertRightHandComicScript(RightHandComicScript rightHandComicScript) {
        rightHandComicScript.setCreateTime(DateUtils.getNowDate());
        return this.save(rightHandComicScript) ? 1 : 0;
    }

    @Override
    public int updateRightHandComicScript(RightHandComicScript rightHandComicScript) {
        rightHandComicScript.setUpdateTime(DateUtils.getNowDate());
        return this.updateById(rightHandComicScript) ? 1 : 0;
    }

    @Override
    public int deleteRightHandComicScriptByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        return this.removeByIds(Arrays.asList(ids)) ? 1 : 0;
    }

    @Override
    public int deleteRightHandComicScriptById(Long id) {
        if (id == null) {
            return 0;
        }
        return this.removeById(id) ? 1 : 0;
    }
}
