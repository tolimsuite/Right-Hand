package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.platform.service.IAdminBrandConfigService;
import cn.tolim.righthand.communal.annotation.Anonymous;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.result.AjaxResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/adminBrand")
public class AdminBrandConfigController extends BaseController {
    @Autowired
    private IAdminBrandConfigService adminBrandConfigService;

    @Anonymous
    @GetMapping("/public")
    public AjaxResult getPublicConfig() {
        return success(adminBrandConfigService.getPublicConfig());
    }
}
