package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.asset.service.impl.OfficialComicAssetImportService;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicAsset;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicAssetService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.poi.ExcelUtil;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.page.TableDataInfo;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@RequestMapping(API_PATH + "/comicasset")
@Tag(name = "Admin official asset management")
public class RightHandComicAssetController extends BaseController {
    @Autowired
    private IRightHandComicAssetService rightHandComicAssetService;

    @Autowired
    private OfficialComicAssetImportService officialComicAssetImportService;

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-comicasset:list')")
    @GetMapping("/list")
    @Operation(
            summary = "Queries the official asset list",
            description =
                    "Style assets support category filtering, with recommended items first, then sort number ascending, then ID ascending")
    public TableDataInfo list(RightHandComicAsset rightHandComicAsset) {
        startPage();
        List<RightHandComicAsset> list = rightHandComicAssetService.selectRightHandComicAssetList(rightHandComicAsset);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-comicasset:export')")
    @Log(title = "项目提取资产", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, RightHandComicAsset rightHandComicAsset) {
        List<RightHandComicAsset> list = rightHandComicAssetService.selectRightHandComicAssetList(rightHandComicAsset);
        ExcelUtil<RightHandComicAsset> util = new ExcelUtil<RightHandComicAsset>(RightHandComicAsset.class);
        util.exportExcel(response, list, "项目提取资产数据");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-comicasset:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(rightHandComicAssetService.selectRightHandComicAssetById(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-comicasset:list')")
    @GetMapping("/style/categories")
    @Operation(summary = "Queries style category options")
    public AjaxResult styleCategories() {
        return success(rightHandComicAssetService.listStyleCategoryOptions(false));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-comicasset:edit')")
    @Log(title = "官方素材-导入上游初始化数据", businessType = BusinessType.IMPORT)
    @PostMapping("/official/import")
    @Operation(
            summary = "Imports the official RightHand comic asset presets",
            description =
                    "Idempotently imports 306 official asset rows and 51 built-in style category relations from the bundled upstream seed; user private assets are never touched")
    public AjaxResult importOfficialAssets() {
        return success(officialComicAssetImportService.importOfficialAssets());
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-comicasset:add')")
    @Log(
            title = "项目提取资产",
            businessType = BusinessType.INSERT,
            excludeParamNames = {"hiddenStylePromptJson"})
    @PostMapping
    public AjaxResult add(@RequestBody RightHandComicAsset rightHandComicAsset) {
        rightHandComicAsset.setCreateBy(getUsername());
        return toAjax(rightHandComicAssetService.insertRightHandComicAsset(rightHandComicAsset));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-comicasset:edit')")
    @Log(
            title = "项目提取资产",
            businessType = BusinessType.UPDATE,
            excludeParamNames = {"hiddenStylePromptJson"})
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandComicAsset rightHandComicAsset) {
        rightHandComicAsset.setUpdateBy(getUsername());
        return toAjax(rightHandComicAssetService.updateRightHandComicAsset(rightHandComicAsset));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-comicasset:remove')")
    @Log(title = "项目提取资产", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        return toAjax(rightHandComicAssetService.deleteRightHandComicAssetByIds(ids));
    }
}
