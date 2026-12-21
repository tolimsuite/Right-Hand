package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.orchestration.IAiOrchestrationService;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModelFuncConfig;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelFuncConfigService;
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
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(API_PATH + "/funcconfig")
public class RightHandAiModelFuncConfigController extends BaseController {
    @Autowired
    private IRightHandAiModelFuncConfigService rightHandAiModelFuncConfigService;

    @Autowired
    private IAiOrchestrationService orchestrationService;

    @Autowired
    private cn.tolim.righthand.application.core.model.definition.ModelBusinessBindingService modelBindings;

    @PreAuthorize("@ss.hasAnyPermi('right-hand:funcconfig:query,right-hand:funcconfig:list')")
    @GetMapping("/list")
    public TableDataInfo list(RightHandAiModelFuncConfig rightHandAiModelFuncConfig) {
        startPage();
        List<RightHandAiModelFuncConfig> list =
                rightHandAiModelFuncConfigService.selectRightHandAiModelFuncConfigList(rightHandAiModelFuncConfig);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:funcconfig:export')")
    @Log(title = "AI模型功能配置", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, RightHandAiModelFuncConfig rightHandAiModelFuncConfig) {
        List<RightHandAiModelFuncConfig> list =
                rightHandAiModelFuncConfigService.selectRightHandAiModelFuncConfigList(rightHandAiModelFuncConfig);
        ExcelUtil<RightHandAiModelFuncConfig> util =
                new ExcelUtil<RightHandAiModelFuncConfig>(RightHandAiModelFuncConfig.class);
        util.exportExcel(response, list, "AI模型功能配置数据");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:funcconfig:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        RightHandAiModelFuncConfig config = rightHandAiModelFuncConfigService.selectRightHandAiModelFuncConfigById(id);
        if (config != null) config.setModelBindings(modelBindings.forFunction(config.getFuncCode()));
        return success(config);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:funcconfig:add')")
    @Log(title = "AI模型功能配置", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody RightHandAiModelFuncConfig rightHandAiModelFuncConfig) {
        return toAjax(modelBindings.saveFunction(rightHandAiModelFuncConfig, true, getUsername()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:funcconfig:edit')")
    @Log(title = "AI模型功能配置", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandAiModelFuncConfig rightHandAiModelFuncConfig) {
        return toAjax(modelBindings.saveFunction(rightHandAiModelFuncConfig, false, getUsername()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:funcconfig:remove')")
    @Log(title = "AI模型功能配置", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        return toAjax(modelBindings.deleteFunctions(ids));
    }
}
