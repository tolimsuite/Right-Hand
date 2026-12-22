package cn.tolim.righthand.consumer.billing;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.user.service.IUserBalanceService;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Current logged-in user's balance, backed by the same profile ledger as admin adjustments. */
@RestController
@RequestMapping(API_PATH + "/user")
public class UserBalanceController extends BaseController {
    @Resource
    private IUserBalanceService userBalanceService;

    @Operation(summary = "Query current user's balance")
    @PostMapping("/balance")
    public AjaxResult balance() {
        return success(userBalanceService.getBalance(SecurityUtils.getUserId()));
    }
}
