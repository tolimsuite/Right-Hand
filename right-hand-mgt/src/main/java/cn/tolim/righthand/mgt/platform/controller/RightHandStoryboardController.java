package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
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
@RequestMapping(API_PATH + "/storyboard")
public class RightHandStoryboardController extends BaseController {
    @Autowired
    private IRightHandStoryboardService rightHandStoryboardService;

    @PreAuthorize("@ss.hasPermi('right-hand:storyboard:list')")
    @GetMapping("/list")
    public TableDataInfo list(RightHandStoryboard rightHandStoryboard) {
        startPage();
        List<RightHandStoryboard> list = rightHandStoryboardService.selectRightHandStoryboardList(rightHandStoryboard);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:storyboard:export')")
    @Log(title = "分镜时间轴主", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, RightHandStoryboard rightHandStoryboard) {
        List<RightHandStoryboard> list = rightHandStoryboardService.selectRightHandStoryboardList(rightHandStoryboard);
        ExcelUtil<RightHandStoryboard> util = new ExcelUtil<RightHandStoryboard>(RightHandStoryboard.class);
        util.exportExcel(response, list, "分镜时间轴主数据");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:storyboard:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(rightHandStoryboardService.selectRightHandStoryboardById(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:storyboard:add')")
    @Log(title = "分镜时间轴主", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody RightHandStoryboard rightHandStoryboard) {
        return toAjax(rightHandStoryboardService.insertRightHandStoryboard(rightHandStoryboard));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:storyboard:edit')")
    @Log(title = "分镜时间轴主", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandStoryboard rightHandStoryboard) {
        return toAjax(rightHandStoryboardService.updateRightHandStoryboard(rightHandStoryboard));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:storyboard:remove')")
    @Log(title = "分镜时间轴主", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        return toAjax(rightHandStoryboardService.deleteRightHandStoryboardByIds(ids));
    }
}
