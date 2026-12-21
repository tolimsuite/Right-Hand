package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.platform.domain.RightHandAiVoiceTag;
import cn.tolim.righthand.application.core.voice.dto.VoiceTagListRequest;
import cn.tolim.righthand.application.core.voice.dto.VoiceTagUpsertRequest;
import cn.tolim.righthand.application.core.voice.service.IVoiceTagBusinessService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.page.TableDataInfo;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import java.util.List;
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
@RequestMapping(API_PATH + "/voice-tag")
public class RightHandAiVoiceTagController extends BaseController {
    @Resource
    private IVoiceTagBusinessService voiceTagBusinessService;

    @PreAuthorize("@ss.hasPermi('right-hand:voice-tag:list')")
    @PostMapping("/list")
    public TableDataInfo list(@RequestBody VoiceTagListRequest request) {
        startPage();
        List<RightHandAiVoiceTag> list = voiceTagBusinessService.listVoiceTags(request);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:voice-tag:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(voiceTagBusinessService.getVoiceTagDetail(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:voice-tag:add')")
    @Log(title = "音色标签", businessType = BusinessType.INSERT)
    @PostMapping("/add")
    public AjaxResult add(@Valid @RequestBody VoiceTagUpsertRequest request) {
        Long id = voiceTagBusinessService.createVoiceTag(request);
        return success(id);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:voice-tag:edit')")
    @Log(title = "音色标签", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@Valid @RequestBody VoiceTagUpsertRequest request) {
        voiceTagBusinessService.updateVoiceTag(request);
        return success();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:voice-tag:remove')")
    @Log(title = "音色标签", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        voiceTagBusinessService.deleteVoiceTags(ids);
        return success();
    }
}
