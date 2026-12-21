package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.platform.domain.RightHandGenAgentPool;
import cn.tolim.righthand.application.core.platform.service.IRightHandGenAgentPoolService;
import cn.tolim.righthand.application.core.projectgenconfig.matrix.IGenAgentPoolAdminService;
import cn.tolim.righthand.application.core.projectgenconfig.matrix.dto.GenPoolSaveCellRequest;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.communal.utils.poi.ExcelUtil;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.page.TableDataInfo;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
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
@RequestMapping(API_PATH + "/genagentpool")
public class RightHandGenAgentPoolController extends BaseController {
    @Autowired
    private IRightHandGenAgentPoolService rightHandGenAgentPoolService;

    @Autowired
    private IGenAgentPoolAdminService genAgentPoolAdminService;

    @PreAuthorize("@ss.hasPermi('right-hand:genagentpool:list')")
    @GetMapping("/matrix")
    public AjaxResult matrix(String step) {
        return AjaxResult.success(genAgentPoolAdminService.listMatrix(step));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:genagentpool:list')")
    @GetMapping("/options")
    public AjaxResult options(String biz) {
        return AjaxResult.success(genAgentPoolAdminService.getOptions(biz));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:genagentpool:edit')")
    @Log(title = "智能体矩阵", businessType = BusinessType.UPDATE)
    @PostMapping("/matrix/save")
    public AjaxResult saveCell(@Valid @RequestBody GenPoolSaveCellRequest request) {
        genAgentPoolAdminService.saveCell(request, SecurityUtils.getUsername());
        return AjaxResult.success(Messages.get("message.consumer.projectgenconfig.project_gen_config_controller.1"));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:genagentpool:remove')")
    @Log(title = "智能体矩阵", businessType = BusinessType.DELETE)
    @PostMapping("/matrix/delete")
    public AjaxResult deleteCell(@RequestBody GenPoolSaveCellRequest request) {
        genAgentPoolAdminService.deleteCell(
                request.getStep(),
                request.getBizCategoryCode(),
                request.getCreationMode(),
                request.getScriptType(),
                SecurityUtils.getUsername());
        return AjaxResult.success(Messages.get("message.consumer.asset.controller.user_comic_asset_controller.3"));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:genagentpool:list')")
    @GetMapping("/list")
    public TableDataInfo list(RightHandGenAgentPool rightHandGenAgentPool) {
        startPage();
        List<RightHandGenAgentPool> list =
                rightHandGenAgentPoolService.selectRightHandGenAgentPoolList(rightHandGenAgentPool);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:genagentpool:export')")
    @Log(title = "智能体可选池", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, RightHandGenAgentPool rightHandGenAgentPool) {
        List<RightHandGenAgentPool> list =
                rightHandGenAgentPoolService.selectRightHandGenAgentPoolList(rightHandGenAgentPool);
        ExcelUtil<RightHandGenAgentPool> util = new ExcelUtil<RightHandGenAgentPool>(RightHandGenAgentPool.class);
        util.exportExcel(response, list, "智能体可选池数据");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:genagentpool:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(rightHandGenAgentPoolService.selectRightHandGenAgentPoolById(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:genagentpool:add')")
    @Log(title = "智能体可选池", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody RightHandGenAgentPool rightHandGenAgentPool) {
        return toAjax(rightHandGenAgentPoolService.insertRightHandGenAgentPool(rightHandGenAgentPool));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:genagentpool:edit')")
    @Log(title = "智能体可选池", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandGenAgentPool rightHandGenAgentPool) {
        return toAjax(rightHandGenAgentPoolService.updateRightHandGenAgentPool(rightHandGenAgentPool));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:genagentpool:remove')")
    @Log(title = "智能体可选池", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        return toAjax(rightHandGenAgentPoolService.deleteRightHandGenAgentPoolByIds(ids));
    }
}
