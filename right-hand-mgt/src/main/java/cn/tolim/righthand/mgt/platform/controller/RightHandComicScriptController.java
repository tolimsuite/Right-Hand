package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.platform.domain.RightHandComicScript;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicScriptService;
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
@RequestMapping(API_PATH + "/script")
public class RightHandComicScriptController extends BaseController {
    @Autowired
    private IRightHandComicScriptService rightHandComicScriptService;

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-script:list')")
    @GetMapping("/list")
    public TableDataInfo list(RightHandComicScript rightHandComicScript) {
        startPage();
        List<RightHandComicScript> list =
                rightHandComicScriptService.selectRightHandComicScriptList(rightHandComicScript);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-script:export')")
    @Log(title = "剧本原文与简化版", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, RightHandComicScript rightHandComicScript) {
        List<RightHandComicScript> list =
                rightHandComicScriptService.selectRightHandComicScriptList(rightHandComicScript);
        ExcelUtil<RightHandComicScript> util = new ExcelUtil<RightHandComicScript>(RightHandComicScript.class);
        util.exportExcel(response, list, "剧本原文与简化版数据");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-script:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(rightHandComicScriptService.selectRightHandComicScriptById(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-script:add')")
    @Log(title = "剧本原文与简化版", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody RightHandComicScript rightHandComicScript) {
        return toAjax(rightHandComicScriptService.insertRightHandComicScript(rightHandComicScript));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-script:edit')")
    @Log(title = "剧本原文与简化版", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandComicScript rightHandComicScript) {
        return toAjax(rightHandComicScriptService.updateRightHandComicScript(rightHandComicScript));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-script:remove')")
    @Log(title = "剧本原文与简化版", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        return toAjax(rightHandComicScriptService.deleteRightHandComicScriptByIds(ids));
    }
}
