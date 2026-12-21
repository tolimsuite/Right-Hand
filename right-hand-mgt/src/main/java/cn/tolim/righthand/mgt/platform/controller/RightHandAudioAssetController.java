package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.asset.audio.dto.AudioAssetListRequest;
import cn.tolim.righthand.application.core.asset.audio.service.IAudioAssetBusinessService;
import cn.tolim.righthand.application.core.asset.audio.vo.AudioAssetVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioAsset;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.poi.ExcelUtil;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.result.AjaxResult;
import com.baomidou.mybatisplus.core.metadata.IPage;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/audio-asset")
public class RightHandAudioAssetController extends BaseController {

    @Resource
    private IAudioAssetBusinessService audioAssetBusinessService;

    @PreAuthorize("@ss.hasPermi('right-hand:audio-asset:list')")
    @PostMapping("/list")
    public AjaxResult list(@RequestBody AudioAssetListRequest request) {
        IPage<AudioAssetVO> page = audioAssetBusinessService.listForAdmin(request);
        AjaxResult ajax = AjaxResult.success();
        ajax.put("data", page.getRecords());
        ajax.put("total", page.getTotal());
        ajax.put("pageNum", page.getCurrent());
        ajax.put("pageSize", page.getSize());
        return ajax;
    }

    @PreAuthorize("@ss.hasPermi('right-hand:audio-asset:query')")
    @GetMapping("/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(audioAssetBusinessService.getDetailForAdmin(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:audio-asset:remove')")
    @Log(title = "音频资产", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        audioAssetBusinessService.deleteForAdmin(ids);
        return success();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:audio-asset:export')")
    @Log(title = "音频资产", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, @RequestBody AudioAssetListRequest request) {
        List<RightHandAudioAsset> list = audioAssetBusinessService.listEntitiesForExport(request);
        ExcelUtil<RightHandAudioAsset> util = new ExcelUtil<>(RightHandAudioAsset.class);
        util.exportExcel(response, list, "音频资产数据");
    }
}
