package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.platform.domain.RightHandEpisodeEditor;
import cn.tolim.righthand.application.core.platform.service.IRightHandEpisodeEditorService;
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
@RequestMapping(API_PATH + "/pisodeeditor")
public class RightHandEpisodeEditorController extends BaseController {
    @Autowired
    private IRightHandEpisodeEditorService rightHandEpisodeEditorService;

    @PreAuthorize("@ss.hasPermi('right-hand:pisodeeditor:list')")
    @GetMapping("/list")
    public TableDataInfo list(RightHandEpisodeEditor rightHandEpisodeEditor) {
        startPage();
        List<RightHandEpisodeEditor> list =
                rightHandEpisodeEditorService.selectRightHandEpisodeEditorList(rightHandEpisodeEditor);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:pisodeeditor:export')")
    @Log(title = "剧集视频剪辑与成片最新状态", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, RightHandEpisodeEditor rightHandEpisodeEditor) {
        List<RightHandEpisodeEditor> list =
                rightHandEpisodeEditorService.selectRightHandEpisodeEditorList(rightHandEpisodeEditor);
        ExcelUtil<RightHandEpisodeEditor> util = new ExcelUtil<RightHandEpisodeEditor>(RightHandEpisodeEditor.class);
        util.exportExcel(response, list, "剧集视频剪辑与成片最新状态数据");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:pisodeeditor:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(rightHandEpisodeEditorService.selectRightHandEpisodeEditorById(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:pisodeeditor:add')")
    @Log(title = "剧集视频剪辑与成片最新状态", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody RightHandEpisodeEditor rightHandEpisodeEditor) {
        return toAjax(rightHandEpisodeEditorService.insertRightHandEpisodeEditor(rightHandEpisodeEditor));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:pisodeeditor:edit')")
    @Log(title = "剧集视频剪辑与成片最新状态", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandEpisodeEditor rightHandEpisodeEditor) {
        return toAjax(rightHandEpisodeEditorService.updateRightHandEpisodeEditor(rightHandEpisodeEditor));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:pisodeeditor:remove')")
    @Log(title = "剧集视频剪辑与成片最新状态", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        return toAjax(rightHandEpisodeEditorService.deleteRightHandEpisodeEditorByIds(ids));
    }
}
