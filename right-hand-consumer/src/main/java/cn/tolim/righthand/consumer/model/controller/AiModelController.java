package cn.tolim.righthand.consumer.model.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.model.dto.AiModelByFuncRequest;
import cn.tolim.righthand.application.core.model.dto.AiModelListRequest;
import cn.tolim.righthand.application.core.model.service.IAiModelBusinessService;
import cn.tolim.righthand.application.core.model.util.AiModelClientDisplaySorter;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/user/model")
public class AiModelController extends BaseController {
    @Resource
    private IAiModelBusinessService aiModelBusinessService;

    @PostMapping("/list")
    public AjaxResult list(@RequestBody AiModelListRequest request) {
        return success(AiModelClientDisplaySorter.sortedModels(aiModelBusinessService.listAvailableModels(request)));
    }

    @PostMapping("/listByFunc")
    public AjaxResult listByFunc(@Valid @RequestBody AiModelByFuncRequest request) {
        return success(
                AiModelClientDisplaySorter.sortedGroups(aiModelBusinessService.listAvailableModelsGroupedByFuncCodes(
                        request.resolveFuncCodes(),
                        request.getProjectId(),
                        request.getEpisodeId(),
                        SecurityUtils.getUserId())));
    }
}
