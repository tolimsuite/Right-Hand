package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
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
@RequestMapping(API_PATH + "/comicepisode")
public class RightHandComicEpisodeController extends BaseController {
    @Autowired
    private IRightHandComicEpisodeService rightHandComicEpisodeService;

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-comicepisode:list')")
    @GetMapping("/list")
    public TableDataInfo list(RightHandComicEpisode rightHandComicEpisode) {
        startPage();
        List<RightHandComicEpisode> list =
                rightHandComicEpisodeService.selectRightHandComicEpisodeList(rightHandComicEpisode);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-comicepisode:export')")
    @Log(title = "剧集信息", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, RightHandComicEpisode rightHandComicEpisode) {
        List<RightHandComicEpisode> list =
                rightHandComicEpisodeService.selectRightHandComicEpisodeList(rightHandComicEpisode);
        ExcelUtil<RightHandComicEpisode> util = new ExcelUtil<RightHandComicEpisode>(RightHandComicEpisode.class);
        util.exportExcel(response, list, "剧集信息数据");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-comicepisode:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(rightHandComicEpisodeService.selectRightHandComicEpisodeById(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-comicepisode:add')")
    @Log(title = "剧集信息", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody RightHandComicEpisode rightHandComicEpisode) {
        return toAjax(rightHandComicEpisodeService.insertRightHandComicEpisode(rightHandComicEpisode));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-comicepisode:edit')")
    @Log(title = "剧集信息", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandComicEpisode rightHandComicEpisode) {
        return toAjax(rightHandComicEpisodeService.updateRightHandComicEpisode(rightHandComicEpisode));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-comicepisode:remove')")
    @Log(title = "剧集信息", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        return toAjax(rightHandComicEpisodeService.deleteRightHandComicEpisodeByIds(ids));
    }
}
