package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.platform.domain.RightHandUserComicAsset;
import cn.tolim.righthand.application.core.platform.service.IRightHandUserComicAssetService;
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
@RequestMapping(API_PATH + "/assetuser")
public class RightHandUserComicAssetController extends BaseController {
    @Autowired
    private IRightHandUserComicAssetService rightHandUserComicAssetService;

    @PreAuthorize("@ss.hasPermi('right-hand:assetuser:list')")
    @GetMapping("/list")
    public TableDataInfo list(RightHandUserComicAsset rightHandUserComicAsset) {
        startPage();
        List<RightHandUserComicAsset> list =
                rightHandUserComicAssetService.selectRightHandUserComicAssetList(rightHandUserComicAsset);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:assetuser:export')")
    @Log(title = "用户自定义漫画参考资产", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, RightHandUserComicAsset rightHandUserComicAsset) {
        List<RightHandUserComicAsset> list =
                rightHandUserComicAssetService.selectRightHandUserComicAssetList(rightHandUserComicAsset);
        ExcelUtil<RightHandUserComicAsset> util = new ExcelUtil<RightHandUserComicAsset>(RightHandUserComicAsset.class);
        util.exportExcel(response, list, "用户自定义漫画参考资产数据");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:assetuser:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(rightHandUserComicAssetService.selectRightHandUserComicAssetById(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:assetuser:add')")
    @Log(
            title = "用户自定义漫画参考资产",
            businessType = BusinessType.INSERT,
            excludeParamNames = {"hiddenStylePromptJson"})
    @PostMapping
    public AjaxResult add(@RequestBody RightHandUserComicAsset rightHandUserComicAsset) {
        rightHandUserComicAsset.setCreateBy(getUsername());
        return toAjax(rightHandUserComicAssetService.insertRightHandUserComicAsset(rightHandUserComicAsset));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:assetuser:edit')")
    @Log(
            title = "用户自定义漫画参考资产",
            businessType = BusinessType.UPDATE,
            excludeParamNames = {"hiddenStylePromptJson"})
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandUserComicAsset rightHandUserComicAsset) {
        rightHandUserComicAsset.setUpdateBy(getUsername());
        return toAjax(rightHandUserComicAssetService.updateRightHandUserComicAsset(rightHandUserComicAsset));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:assetuser:remove')")
    @Log(title = "用户自定义漫画参考资产", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        return toAjax(rightHandUserComicAssetService.deleteRightHandUserComicAssetByIds(ids));
    }
}
