package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneForm;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormService;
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
@RequestMapping(API_PATH + "/rolepropsceneform")
public class RightHandRolePropSceneFormController extends BaseController {
    @Autowired
    private IRightHandRolePropSceneFormService rightHandRolePropSceneFormService;

    @PreAuthorize("@ss.hasPermi('right-hand:rolepropsceneform:list')")
    @GetMapping("/list")
    public TableDataInfo list(RightHandRolePropSceneForm rightHandRolePropSceneForm) {
        startPage();
        List<RightHandRolePropSceneForm> list =
                rightHandRolePropSceneFormService.selectRightHandRolePropSceneFormList(rightHandRolePropSceneForm);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:rolepropsceneform:export')")
    @Log(title = "角色道具场景形态(从)", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, RightHandRolePropSceneForm rightHandRolePropSceneForm) {
        List<RightHandRolePropSceneForm> list =
                rightHandRolePropSceneFormService.selectRightHandRolePropSceneFormList(rightHandRolePropSceneForm);
        ExcelUtil<RightHandRolePropSceneForm> util =
                new ExcelUtil<RightHandRolePropSceneForm>(RightHandRolePropSceneForm.class);
        util.exportExcel(response, list, "角色道具场景形态(从)数据");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:rolepropsceneform:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(rightHandRolePropSceneFormService.selectRightHandRolePropSceneFormById(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:rolepropsceneform:add')")
    @Log(title = "角色道具场景形态(从)", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody RightHandRolePropSceneForm rightHandRolePropSceneForm) {
        return toAjax(rightHandRolePropSceneFormService.insertRightHandRolePropSceneForm(rightHandRolePropSceneForm));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:rolepropsceneform:edit')")
    @Log(title = "角色道具场景形态(从)", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandRolePropSceneForm rightHandRolePropSceneForm) {
        return toAjax(rightHandRolePropSceneFormService.updateRightHandRolePropSceneForm(rightHandRolePropSceneForm));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:rolepropsceneform:remove')")
    @Log(title = "角色道具场景形态(从)", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        return toAjax(rightHandRolePropSceneFormService.deleteRightHandRolePropSceneFormByIds(ids));
    }
}
