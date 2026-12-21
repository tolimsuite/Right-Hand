package cn.tolim.righthand.consumer.media.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.media.dto.OfficialAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.service.IMediaGenerationService;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.result.AjaxResult;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(API_PATH + "/user/audio")
@RequiredArgsConstructor
public class OfficialAudioController extends BaseController {
    private final IMediaGenerationService generation;
    private final cn.tolim.righthand.application.core.billing.service.AssistantMediaBillingQuoteService quotes;
    private final cn.tolim.righthand.application.core.media.provider.audio.OfficialAudioTaskAccess tasks;
    private final cn.tolim.righthand.application.core.storyboard.service.IStoryboardWorkbenchService storyboard;

    @PostMapping("/quote")
    public AjaxResult quote(@RequestBody OfficialAudioGenerateRequest input) {
        return success(quotes.quoteAudio(input.toInternal(SecurityUtils.getUserId())));
    }

    @PostMapping("/generate")
    public AjaxResult generate(@RequestBody OfficialAudioGenerateRequest input) {
        input.requireSubmissionKey();
        var request = input.toInternal(SecurityUtils.getUserId());
        var previous = tasks.replay(request);
        if (previous != null) return success(previous);
        return success(cn.tolim.righthand.application.core.media.dto.OfficialAudioTaskView.from(
                generation.generateAudio(request)));
    }

    @PostMapping("/task/status")
    public AjaxResult status(
            @jakarta.validation.Valid @RequestBody
                    cn.tolim.righthand.application.core.media.dto.OfficialAudioTaskQuery input) {
        return success(tasks.query(input.taskId(), SecurityUtils.getUserId()));
    }

    @PostMapping("/storyboard/soundtrack/quote")
    public AjaxResult quoteStoryboardSoundtrack(
            @jakarta.validation.Valid @RequestBody
                    cn.tolim.righthand.application.core.storyboard.dto.StoryboardSoundtrackRequest input) {
        return success(quotes.quoteAudio(storyboard.prepareVideoSoundtrack(input, SecurityUtils.getUserId())));
    }

    @PostMapping("/storyboard/soundtrack/generate")
    public AjaxResult generateStoryboardSoundtrack(
            @jakarta.validation.Valid @RequestBody
                    cn.tolim.righthand.application.core.storyboard.dto.StoryboardSoundtrackRequest input) {
        input.request().requireSubmissionKey();
        var request = storyboard.prepareVideoSoundtrack(input, SecurityUtils.getUserId());
        var previous = tasks.replay(request);
        if (previous != null) return success(previous);
        return success(cn.tolim.righthand.application.core.media.dto.OfficialAudioTaskView.from(
                generation.generateAudio(request)));
    }
}
