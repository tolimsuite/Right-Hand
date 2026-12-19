package cn.tolim.righthand.application.core.project.service;

import cn.tolim.righthand.application.core.project.dto.PublicVideoQueryRequest;
import cn.tolim.righthand.application.core.project.vo.PublicProjectDetailVO;
import cn.tolim.righthand.support.result.AjaxResult;

public interface IPublicProjectBusinessService {
    AjaxResult listPublicVideo(PublicVideoQueryRequest request);

    PublicProjectDetailVO getPublicProjectDetail(Long projectId);
}
