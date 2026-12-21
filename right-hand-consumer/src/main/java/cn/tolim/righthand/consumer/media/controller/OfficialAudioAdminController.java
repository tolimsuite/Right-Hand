package cn.tolim.righthand.consumer.media.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.media.dto.OfficialAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.audio.OfficialAudioContractRegistry;
import cn.tolim.righthand.application.core.media.service.IMediaGenerationService;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.result.AjaxResult;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(API_PATH + "/officialAudio")
@RequiredArgsConstructor
public class OfficialAudioAdminController extends BaseController {
    private final OfficialAudioContractRegistry contracts;
    private final IMediaGenerationService generation;
    private final cn.tolim.righthand.application.core.media.provider.audio.OfficialAudioTaskAccess tasks;

    @GetMapping("/contracts")
    @PreAuthorize("@ss.hasAnyPermi('right-hand:right-hand-model:add,right-hand:right-hand-model:edit')")
    public AjaxResult contracts(@RequestParam(required = false) String vendor) {
        return success(contracts.catalog(vendor));
    }

    @GetMapping("/template")
    @PreAuthorize("@ss.hasAnyPermi('right-hand:right-hand-model:add,right-hand:right-hand-model:edit')")
    public AjaxResult template(@RequestParam String model) {
        return success(contracts.template(model));
    }

    @PostMapping("/generate")
    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:edit')")
    public AjaxResult generate(@RequestBody OfficialAudioGenerateRequest input) {
        input.requireSubmissionKey();
        Long admin = SecurityUtils.getUserId();
        var request = input.toInternal(-admin);
        var previous = tasks.replay(request);
        if (previous != null) return success(previous);
        return success(cn.tolim.righthand.application.core.media.dto.OfficialAudioTaskView.from(
                generation.generateOperatorAudio(request, admin)));
    }

    @PostMapping("/task/status")
    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:edit')")
    public AjaxResult status(
            @jakarta.validation.Valid @RequestBody
                    cn.tolim.righthand.application.core.media.dto.OfficialAudioTaskQuery input) {
        return success(tasks.query(input.taskId(), -SecurityUtils.getUserId()));
    }
}
