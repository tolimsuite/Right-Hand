package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.dashboard.service.IDashboardStatService;
import cn.tolim.righthand.application.core.dashboard.vo.DashboardOverviewVO;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/dashboard")
public class RightHandDashboardController extends BaseController {
    @Resource
    private IDashboardStatService dashboardStatService;

    @GetMapping("/overview")
    @PreAuthorize("@ss.isBackendUser()")
    public AjaxResult overview() {
        DashboardOverviewVO vo = dashboardStatService.getOverview();
        return AjaxResult.success(vo);
    }
}
