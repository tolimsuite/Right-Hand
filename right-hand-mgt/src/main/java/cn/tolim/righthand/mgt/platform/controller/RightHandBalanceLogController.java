package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.platform.domain.RightHandBalanceLog;
import cn.tolim.righthand.application.core.platform.service.IRightHandBalanceLogService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.poi.ExcelUtil;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.page.TableDataInfo;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/balancelog")
public class RightHandBalanceLogController extends BaseController {
    @Autowired
    private IRightHandBalanceLogService rightHandBalanceLogService;

    @PreAuthorize("@ss.hasPermi('right-hand:balancelog:list')")
    @GetMapping("/list")
    public TableDataInfo list(RightHandBalanceLog rightHandBalanceLog) {
        startPage();
        List<RightHandBalanceLog> list = rightHandBalanceLogService.selectRightHandBalanceLogList(rightHandBalanceLog);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:balancelog:export')")
    @Log(title = "余额变动记录", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, RightHandBalanceLog rightHandBalanceLog) {
        List<RightHandBalanceLog> list = rightHandBalanceLogService.selectRightHandBalanceLogList(rightHandBalanceLog);
        ExcelUtil<RightHandBalanceLog> util = new ExcelUtil<RightHandBalanceLog>(RightHandBalanceLog.class);
        util.exportExcel(response, list, "余额变动记录数据");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:balancelog:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(rightHandBalanceLogService.selectRightHandBalanceLogById(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:balancelog:add')")
    @Log(title = "余额变动记录", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody RightHandBalanceLog rightHandBalanceLog) {
        return AjaxResult.error(
                403, Messages.get("message.mgt.platform.controller.right_hand_balance_log_controller.1"));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:balancelog:edit')")
    @Log(title = "余额变动记录", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandBalanceLog rightHandBalanceLog) {
        return AjaxResult.error(
                403, Messages.get("message.mgt.platform.controller.right_hand_balance_log_controller.2"));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:balancelog:remove')")
    @Log(title = "余额变动记录", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        return AjaxResult.error(
                403, Messages.get("message.mgt.platform.controller.right_hand_balance_log_controller.3"));
    }
}
