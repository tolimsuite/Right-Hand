package cn.tolim.righthand.application.core.skill.service;

import cn.tolim.righthand.application.core.skill.vo.SkillCatalogVO;
import java.util.List;

public interface ISkillCatalogService {
    List<SkillCatalogVO.Item> listEntrypoints();
}
