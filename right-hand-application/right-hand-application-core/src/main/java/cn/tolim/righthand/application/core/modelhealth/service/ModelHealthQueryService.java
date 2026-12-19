package cn.tolim.righthand.application.core.modelhealth.service;

import cn.tolim.righthand.application.core.modelhealth.dto.ModelHealthBoardRequest;
import cn.tolim.righthand.application.core.modelhealth.vo.ModelHealthBoardVO;

public interface ModelHealthQueryService {

    ModelHealthBoardVO queryBoard(ModelHealthBoardRequest request, boolean adminView);

    ModelHealthBoardVO queryAdminOverview();
}
