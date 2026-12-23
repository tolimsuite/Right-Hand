package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.platform.domain.RightHandPromptLib;
import cn.tolim.righthand.application.core.platform.domain.dto.SystemPromptUpdateRequest;
import cn.tolim.righthand.application.core.platform.service.IRightHandPromptLibService;
import cn.tolim.righthand.application.core.prompt.service.impl.OfficialPromptPresetImportService;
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
@RequestMapping(API_PATH + "/promptlib")
public class RightHandPromptLibController extends BaseController {
    @Autowired
    private IRightHandPromptLibService rightHandPromptLibService;

    @Autowired
    private OfficialPromptPresetImportService officialPromptPresetImportService;

    @PreAuthorize("@ss.hasPermi('right-hand:promptlib:list')")
    @GetMapping("/list")
    public TableDataInfo list(RightHandPromptLib rightHandPromptLib) {
        startPage();
        List<RightHandPromptLib> list = rightHandPromptLibService.selectRightHandPromptLibList(rightHandPromptLib);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:promptlib:export')")
    @Log(title = "提示词素材库(官方预设与用户自定义)", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, RightHandPromptLib rightHandPromptLib) {
        List<RightHandPromptLib> list = rightHandPromptLibService.selectRightHandPromptLibList(rightHandPromptLib);
        ExcelUtil<RightHandPromptLib> util = new ExcelUtil<RightHandPromptLib>(RightHandPromptLib.class);
        util.exportExcel(response, list, "提示词素材库(官方预设与用户自定义)数据");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:promptlib:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(rightHandPromptLibService.selectRightHandPromptLibById(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:promptlib:add')")
    @Log(title = "提示词素材库(官方预设与用户自定义)", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody RightHandPromptLib rightHandPromptLib) {
        return toAjax(rightHandPromptLibService.insertRightHandPromptLib(rightHandPromptLib));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:promptlib:edit')")
    @Log(title = "提示词素材库(官方预设与用户自定义)", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandPromptLib rightHandPromptLib) {
        return toAjax(rightHandPromptLibService.updateRightHandPromptLib(rightHandPromptLib));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:promptlib:remove')")
    @Log(title = "提示词素材库(官方预设与用户自定义)", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        return toAjax(rightHandPromptLibService.deleteRightHandPromptLibByIds(ids));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:promptlib:edit')")
    @Log(title = "提示词素材库-导入官方预设", businessType = BusinessType.IMPORT)
    @PostMapping("/official/import")
    public AjaxResult importOfficialPresets() {
        return success(officialPromptPresetImportService.importOfficialPresets());
    }

    @PreAuthorize("@ss.hasPermi('right-hand:promptlib:list')")
    @GetMapping("/systemList")
    public AjaxResult systemList(String promptType) {
        return success(rightHandPromptLibService.selectSystemPromptList(promptType));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:promptlib:edit')")
    @Log(title = "系统提示词管理", businessType = BusinessType.UPDATE)
    @PutMapping("/systemUpdate")
    public AjaxResult systemUpdate(@RequestBody SystemPromptUpdateRequest request) {
        try {
            return success(rightHandPromptLibService.updateSystemPrompt(request));
        } catch (RuntimeException e) {
            return error(e.getMessage());
        }
    }

    @PreAuthorize("@ss.hasPermi('right-hand:promptlib:list')")
    @GetMapping("/systemCheckUpdate")
    public AjaxResult systemCheckUpdate() {
        return success(rightHandPromptLibService.checkSystemPromptUpdate());
    }

    @PreAuthorize("@ss.hasPermi('right-hand:promptlib:query')")
    @GetMapping("/systemVersions/{remark}")
    public AjaxResult systemVersions(@PathVariable("remark") String remark) {
        return success(rightHandPromptLibService.getPromptVersionsByRemark(remark));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:promptlib:edit')")
    @Log(title = "系统提示词管理-拉取更新", businessType = BusinessType.UPDATE)
    @PutMapping("/systemPullUpdate/{remark}")
    public AjaxResult systemPullUpdate(@PathVariable("remark") String remark) {
        try {
            return success(rightHandPromptLibService.pullSystemPromptUpdate(remark));
        } catch (RuntimeException e) {
            return error(e.getMessage());
        }
    }
}
