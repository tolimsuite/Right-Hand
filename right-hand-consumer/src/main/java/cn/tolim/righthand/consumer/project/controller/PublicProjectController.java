package cn.tolim.righthand.consumer.project.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.project.dto.PublicVideoQueryRequest;
import cn.tolim.righthand.application.core.project.dto.UserProjectDetailRequest;
import cn.tolim.righthand.application.core.project.service.IPublicProjectBusinessService;
import cn.tolim.righthand.communal.annotation.Anonymous;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/public/project")
public class PublicProjectController extends BaseController {
    @Resource
    private IPublicProjectBusinessService publicProjectBusinessService;

    @Anonymous
    @PostMapping("/video")
    public AjaxResult listPublicVideo(@RequestBody PublicVideoQueryRequest request) {
        return publicProjectBusinessService.listPublicVideo(request);
    }

    @Anonymous
    @PostMapping("/detail")
    public AjaxResult getPublicProjectDetail(@Valid @RequestBody UserProjectDetailRequest request) {
        return success(publicProjectBusinessService.getPublicProjectDetail(request.getId()));
    }
}
