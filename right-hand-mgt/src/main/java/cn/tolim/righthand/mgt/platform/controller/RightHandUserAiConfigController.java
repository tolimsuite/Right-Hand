package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.platform.domain.RightHandUserAiConfig;
import cn.tolim.righthand.application.core.platform.service.IRightHandUserAiConfigService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.poi.ExcelUtil;
import cn.tolim.righthand.support.enums.BusinessType;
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
@RequestMapping(API_PATH + "/diymodelconfig")
public class RightHandUserAiConfigController extends BaseController {
    @Autowired
    private IRightHandUserAiConfigService rightHandUserAiConfigService;

    @PreAuthorize("@ss.hasPermi('right-hand:diymodelconfig:list')")
    @GetMapping("/list")
    public TableDataInfo list(RightHandUserAiConfig rightHandUserAiConfig) {
        startPage();
        List<RightHandUserAiConfig> list =
                rightHandUserAiConfigService.selectRightHandUserAiConfigList(rightHandUserAiConfig);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:diymodelconfig:export')")
    @Log(title = "用户自定义AI大模型配置(配置覆盖用)", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, RightHandUserAiConfig rightHandUserAiConfig) {
        List<RightHandUserAiConfig> list =
                rightHandUserAiConfigService.selectRightHandUserAiConfigList(rightHandUserAiConfig);
        ExcelUtil<RightHandUserAiConfig> util = new ExcelUtil<RightHandUserAiConfig>(RightHandUserAiConfig.class);
        util.exportExcel(response, list, "用户自定义AI大模型配置(配置覆盖用)数据");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:diymodelconfig:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(rightHandUserAiConfigService.selectRightHandUserAiConfigById(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:diymodelconfig:add')")
    @Log(title = "用户自定义AI大模型配置(配置覆盖用)", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody RightHandUserAiConfig rightHandUserAiConfig) {
        return toAjax(rightHandUserAiConfigService.insertRightHandUserAiConfig(rightHandUserAiConfig));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:diymodelconfig:edit')")
    @Log(title = "用户自定义AI大模型配置(配置覆盖用)", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandUserAiConfig rightHandUserAiConfig) {
        return toAjax(rightHandUserAiConfigService.updateRightHandUserAiConfig(rightHandUserAiConfig));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:diymodelconfig:remove')")
    @Log(title = "用户自定义AI大模型配置(配置覆盖用)", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        return toAjax(rightHandUserAiConfigService.deleteRightHandUserAiConfigByIds(ids));
    }
}
