package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandComicScript;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandComicScriptService extends IService<RightHandComicScript> {
    public RightHandComicScript selectRightHandComicScriptById(Long id);

    public List<RightHandComicScript> selectRightHandComicScriptList(RightHandComicScript rightHandComicScript);

    public int insertRightHandComicScript(RightHandComicScript rightHandComicScript);

    public int updateRightHandComicScript(RightHandComicScript rightHandComicScript);

    public int deleteRightHandComicScriptByIds(Long[] ids);

    public int deleteRightHandComicScriptById(Long id);
}
