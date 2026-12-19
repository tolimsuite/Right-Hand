package cn.tolim.righthand.application.core.prompt.service;

import cn.tolim.righthand.application.core.prompt.dto.EnumDictListRequest;
import cn.tolim.righthand.application.core.prompt.vo.EnumDictGroupVO;
import java.util.List;

public interface IEnumDictService {

    List<EnumDictGroupVO> listEnums(EnumDictListRequest request);
}
