package cn.tolim.righthand.consumer.billing;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.billing.dto.CreditConsumeQueryRequest;
import cn.tolim.righthand.application.core.billing.service.ICreditConsumeQueryService;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/user/credit")
public class CreditConsumeController extends BaseController {
    @Resource
    private ICreditConsumeQueryService creditConsumeQueryService;

    @PostMapping("/consume/list")
    public AjaxResult consumeList(@RequestBody CreditConsumeQueryRequest request) {
        Long userId = SecurityUtils.getUserId();
        return creditConsumeQueryService.queryConsumeDetail(request, userId);
    }
}
