package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.voice.dto.VoiceLibraryListRequest;
import cn.tolim.righthand.application.core.voice.dto.VoiceLibraryStatusRequest;
import cn.tolim.righthand.application.core.voice.dto.VoiceLibraryUpsertRequest;
import cn.tolim.righthand.application.core.voice.service.IVoiceLibraryBusinessService;
import cn.tolim.righthand.application.core.voice.vo.VoiceLibraryVO;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.result.AjaxResult;
import com.baomidou.mybatisplus.core.metadata.IPage;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/voice-library")
public class RightHandAiVoiceLibraryController extends BaseController {
    @Resource
    private IVoiceLibraryBusinessService voiceLibraryBusinessService;

    @PreAuthorize("@ss.hasPermi('right-hand:voice-library:list')")
    @PostMapping("/list")
    public AjaxResult list(@RequestBody VoiceLibraryListRequest request) {
        IPage<VoiceLibraryVO> page = voiceLibraryBusinessService.listForAdmin(request);
        AjaxResult ajax = AjaxResult.success();
        ajax.put("data", page.getRecords());
        ajax.put("total", page.getTotal());
        ajax.put("pageNum", page.getCurrent());
        ajax.put("pageSize", page.getSize());
        return ajax;
    }

    @PreAuthorize("@ss.hasPermi('right-hand:voice-library:query')")
    @GetMapping("/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(voiceLibraryBusinessService.getDetail(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:voice-library:add')")
    @Log(title = "音色库", businessType = BusinessType.INSERT)
    @PostMapping("/add")
    public AjaxResult add(@Valid @RequestBody VoiceLibraryUpsertRequest request) {
        Long id = voiceLibraryBusinessService.createVoice(request);
        return success(id);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:voice-library:edit')")
    @Log(title = "音色库", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@Valid @RequestBody VoiceLibraryUpsertRequest request) {
        voiceLibraryBusinessService.updateVoice(request);
        return success();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:voice-library:edit')")
    @Log(title = "音色库", businessType = BusinessType.UPDATE)
    @PutMapping("/status")
    public AjaxResult updateStatus(@Valid @RequestBody VoiceLibraryStatusRequest request) {
        voiceLibraryBusinessService.updateVoiceStatus(request);
        return success();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:voice-library:remove')")
    @Log(title = "音色库", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        voiceLibraryBusinessService.deleteVoices(ids);
        return success();
    }
}
