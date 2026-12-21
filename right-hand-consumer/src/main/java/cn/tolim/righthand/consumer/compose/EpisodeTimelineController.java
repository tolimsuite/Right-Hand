package cn.tolim.righthand.consumer.compose;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.compose.dto.timeline.EpisodeTimelineGetRequest;
import cn.tolim.righthand.application.core.compose.dto.timeline.EpisodeTimelineResult;
import cn.tolim.righthand.application.core.compose.dto.timeline.EpisodeTimelineSaveRequest;
import cn.tolim.righthand.application.core.compose.service.EpisodeTimelineService;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/user/episode/timeline")
public class EpisodeTimelineController extends BaseController {

    @Resource
    private EpisodeTimelineService episodeTimelineService;

    @PostMapping("/get")
    public AjaxResult get(@RequestBody EpisodeTimelineGetRequest request) {
        EpisodeTimelineResult result = episodeTimelineService.getTimeline(request);
        return success(result);
    }

    @PostMapping("/save")
    public AjaxResult save(@RequestBody EpisodeTimelineSaveRequest request) {
        EpisodeTimelineResult result = episodeTimelineService.saveTimeline(request);
        return success(result);
    }
}
