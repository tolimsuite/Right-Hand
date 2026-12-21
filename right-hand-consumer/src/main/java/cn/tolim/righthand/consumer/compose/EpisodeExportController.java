package cn.tolim.righthand.consumer.compose;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.compose.dto.EpisodeExportRequest;
import cn.tolim.righthand.application.core.compose.dto.EpisodeExportResult;
import cn.tolim.righthand.application.core.compose.dto.EpisodeExportStatusRequest;
import cn.tolim.righthand.application.core.compose.dto.EpisodeExportStatusResult;
import cn.tolim.righthand.application.core.compose.dto.EpisodeFinalVideoDownloadRequest;
import cn.tolim.righthand.application.core.compose.dto.EpisodeSegmentVideosRequest;
import cn.tolim.righthand.application.core.compose.dto.EpisodeSegmentVideosResult;
import cn.tolim.righthand.application.core.compose.dto.EpisodeSegmentZipDownloadRequest;
import cn.tolim.righthand.application.core.compose.service.EpisodeFinalVideoDownloadService;
import cn.tolim.righthand.application.core.compose.service.EpisodeSegmentExportService;
import cn.tolim.righthand.application.core.compose.service.EpisodeSegmentZipService;
import cn.tolim.righthand.application.core.compose.service.VideoComposeService;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.integration.crypto.annotation.CryptoIgnore;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/user/episode/export")
public class EpisodeExportController extends BaseController {

    @Resource
    private VideoComposeService videoComposeService;

    @Resource
    private EpisodeSegmentExportService episodeSegmentExportService;

    @Resource
    private EpisodeSegmentZipService episodeSegmentZipService;

    @Resource
    private EpisodeFinalVideoDownloadService episodeFinalVideoDownloadService;

    @PostMapping
    public AjaxResult export(@RequestBody EpisodeExportRequest request) {
        EpisodeExportResult result = videoComposeService.exportEpisode(request);
        return success(result);
    }

    @PostMapping("/status")
    public AjaxResult status(@RequestBody EpisodeExportStatusRequest request) {
        EpisodeExportStatusResult result = videoComposeService.queryExportStatus(request);
        return success(result);
    }

    @Operation(summary = "Stops video export")
    @PostMapping("/cancel")
    public AjaxResult cancel(@Valid @RequestBody EpisodeExportStatusRequest request) {
        videoComposeService.cancelExport(request);
        return success();
    }

    @PostMapping("/segments")
    public AjaxResult segments(@RequestBody EpisodeSegmentVideosRequest request) {
        EpisodeSegmentVideosResult result = episodeSegmentExportService.listSegmentVideos(request);
        return success(result);
    }

    @CryptoIgnore
    @PostMapping("/segments/zip")
    public void segmentsZip(@RequestBody EpisodeSegmentZipDownloadRequest request, HttpServletResponse response) {
        episodeSegmentZipService.streamSegmentsZip(request, response);
    }

    @CryptoIgnore
    @PostMapping("/download")
    public void download(@RequestBody EpisodeFinalVideoDownloadRequest request, HttpServletResponse response) {
        episodeFinalVideoDownloadService.streamFinalVideo(request, response);
    }
}
