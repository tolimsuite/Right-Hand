package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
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
@RequestMapping(API_PATH + "/project")
public class RightHandComicProjectController extends BaseController {
    @Autowired
    private IRightHandComicProjectService rightHandComicProjectService;

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-project:list')")
    @GetMapping("/list")
    public TableDataInfo list(RightHandComicProject rightHandComicProject) {
        startPage();
        List<RightHandComicProject> list =
                rightHandComicProjectService.selectRightHandComicProjectList(rightHandComicProject);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-project:export')")
    @Log(title = "漫剧项目主", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, RightHandComicProject rightHandComicProject) {
        List<RightHandComicProject> list =
                rightHandComicProjectService.selectRightHandComicProjectList(rightHandComicProject);
        ExcelUtil<RightHandComicProject> util = new ExcelUtil<RightHandComicProject>(RightHandComicProject.class);
        util.exportExcel(response, list, "漫剧项目主数据");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-project:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(rightHandComicProjectService.selectRightHandComicProjectById(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-project:add')")
    @Log(
            title = "漫剧项目主",
            businessType = BusinessType.INSERT,
            excludeParamNames = {"hiddenStylePromptJson"})
    @PostMapping
    public AjaxResult add(@RequestBody RightHandComicProject rightHandComicProject) {
        rightHandComicProject.setCreateBy(getUsername());
        return toAjax(rightHandComicProjectService.insertRightHandComicProject(rightHandComicProject));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-project:edit')")
    @Log(
            title = "漫剧项目主",
            businessType = BusinessType.UPDATE,
            excludeParamNames = {"hiddenStylePromptJson"})
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandComicProject rightHandComicProject) {
        rightHandComicProject.setUpdateBy(getUsername());
        return toAjax(rightHandComicProjectService.updateRightHandComicProject(rightHandComicProject));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-project:remove')")
    @Log(title = "漫剧项目主", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        return toAjax(rightHandComicProjectService.deleteRightHandComicProjectByIds(ids));
    }
}
