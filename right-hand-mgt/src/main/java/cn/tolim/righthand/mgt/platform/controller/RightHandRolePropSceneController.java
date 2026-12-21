package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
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
@RequestMapping(API_PATH + "/scenecp")
public class RightHandRolePropSceneController extends BaseController {
    @Autowired
    private IRightHandRolePropSceneService rightHandRolePropSceneService;

    @PreAuthorize("@ss.hasPermi('right-hand:scenecp:list')")
    @GetMapping("/list")
    public TableDataInfo list(RightHandRolePropScene rightHandRolePropScene) {
        startPage();
        List<RightHandRolePropScene> list =
                rightHandRolePropSceneService.selectRightHandRolePropSceneList(rightHandRolePropScene);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:scenecp:export')")
    @Log(title = "角色道具场景", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, RightHandRolePropScene rightHandRolePropScene) {
        List<RightHandRolePropScene> list =
                rightHandRolePropSceneService.selectRightHandRolePropSceneList(rightHandRolePropScene);
        ExcelUtil<RightHandRolePropScene> util = new ExcelUtil<RightHandRolePropScene>(RightHandRolePropScene.class);
        util.exportExcel(response, list, "角色道具场景数据");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:scenecp:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(rightHandRolePropSceneService.selectRightHandRolePropSceneById(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:scenecp:add')")
    @Log(title = "角色道具场景", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody RightHandRolePropScene rightHandRolePropScene) {
        return toAjax(rightHandRolePropSceneService.insertRightHandRolePropScene(rightHandRolePropScene));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:scenecp:edit')")
    @Log(title = "角色道具场景", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandRolePropScene rightHandRolePropScene) {
        return toAjax(rightHandRolePropSceneService.updateRightHandRolePropScene(rightHandRolePropScene));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:scenecp:remove')")
    @Log(title = "角色道具场景", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        return toAjax(rightHandRolePropSceneService.deleteRightHandRolePropSceneByIds(ids));
    }
}
