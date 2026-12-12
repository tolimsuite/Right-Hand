package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.timeline.TimelineService;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.timeline.TimelineClip;
import cn.tolim.righthand.domain.timeline.TimelineTrack;
import cn.tolim.righthand.request.dto.TimelineClipCreateRequest;
import cn.tolim.righthand.request.dto.TimelineClipUpdateRequest;
import cn.tolim.righthand.request.dto.TimelineClipView;
import cn.tolim.righthand.request.dto.TimelinePageView;
import cn.tolim.righthand.request.dto.TimelineTrackCreateRequest;
import cn.tolim.righthand.request.dto.TimelineTrackUpdateRequest;
import cn.tolim.righthand.request.dto.TimelineTrackView;
import cn.tolim.righthand.request.web.ApiRoutes;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.function.Function;

@RestController
@RequestMapping(ApiRoutes.CANVAS_TIMELINE)
public class TimelineController {

    private static final String DEFAULT_PAGE = "0";
    private static final String DEFAULT_SIZE = "20";

    private final TimelineService timelineService;

    public TimelineController(TimelineService timelineService) {
        this.timelineService = Validate.notNull(timelineService, "timelineService");
    }

    @Operation(summary = "分页查询画布时间线")
    @GetMapping
    public TimelinePageView list(@PathVariable("canvasId") String canvasId,
                                 @RequestParam(name = "page", defaultValue = DEFAULT_PAGE) String page,
                                 @RequestParam(name = "size", defaultValue = DEFAULT_SIZE) String size) {
        PageRequest request = PageRequest.of(parseNumber(page, "page", Integer::parseInt),
                parseNumber(size, "size", Integer::parseInt));
        PageResponse<TimelineService.TrackDetail> found = timelineService.list(Id.of(canvasId), request);
        List<TimelineTrackView> items = found.items().stream()
                .map(detail -> TimelineTrackView.of(detail.track(), detail.clips()))
                .toList();
        return new TimelinePageView(items, found.total(), found.page(), found.size(), found.hasNext());
    }

    @Operation(summary = "创建时间线轨道")
    @PostMapping("/tracks")
    public ResponseEntity<TimelineTrackView> createTrack(@PathVariable("canvasId") String canvasId,
                                                         @Valid @RequestBody TimelineTrackCreateRequest request) {
        TimelineTrack track = timelineService.createTrack(Id.of(canvasId), request.trackType(),
                request.ordinal());
        return ResponseEntity.created(URI.create(trackLocation(canvasId, track.trackId().value())))
                .body(TimelineTrackView.of(track, List.of()));
    }

    @Operation(summary = "查询时间线轨道详情")
    @GetMapping("/tracks/{trackId}")
    public TimelineTrackView findTrack(@PathVariable("canvasId") String canvasId,
                                       @PathVariable("trackId") String trackId) {
        return toView(timelineService.findTrack(Id.of(canvasId), Id.of(trackId)));
    }

    @Operation(summary = "更新时间线轨道")
    @PatchMapping("/tracks/{trackId}")
    public TimelineTrackView updateTrack(@PathVariable("canvasId") String canvasId,
                                         @PathVariable("trackId") String trackId,
                                         @Valid @RequestBody TimelineTrackUpdateRequest request) {
        return toView(timelineService.updateTrack(Id.of(canvasId), Id.of(trackId), request.trackType(),
                request.ordinal()));
    }

    @Operation(summary = "删除时间线轨道")
    @DeleteMapping("/tracks/{trackId}")
    public ResponseEntity<Void> deleteTrack(@PathVariable("canvasId") String canvasId,
                                            @PathVariable("trackId") String trackId) {
        timelineService.deleteTrack(Id.of(canvasId), Id.of(trackId));
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "新增轨道片段")
    @PostMapping("/tracks/{trackId}/clips")
    public ResponseEntity<TimelineClipView> addClip(@PathVariable("canvasId") String canvasId,
                                                    @PathVariable("trackId") String trackId,
                                                    @Valid @RequestBody TimelineClipCreateRequest request) {
        TimelineClip clip = timelineService.addClip(Id.of(canvasId), Id.of(trackId),
                optionalId(request.assetId()), request.startMs(), request.endMs(), request.offsetMs(),
                request.subtitleText());
        URI location = URI.create(trackLocation(canvasId, trackId) + "/clips/" + clip.clipId().value());
        return ResponseEntity.created(location).body(TimelineClipView.of(clip));
    }

    @Operation(summary = "更新轨道片段")
    @PatchMapping("/tracks/{trackId}/clips/{clipId}")
    public TimelineClipView updateClip(@PathVariable("canvasId") String canvasId,
                                       @PathVariable("trackId") String trackId,
                                       @PathVariable("clipId") String clipId,
                                       @Valid @RequestBody TimelineClipUpdateRequest request) {
        return TimelineClipView.of(timelineService.updateClip(Id.of(canvasId), Id.of(trackId), Id.of(clipId),
                optionalId(request.assetId()), request.startMs(), request.endMs(), request.offsetMs(),
                request.subtitleText()));
    }

    @Operation(summary = "删除轨道片段")
    @DeleteMapping("/tracks/{trackId}/clips/{clipId}")
    public ResponseEntity<Void> deleteClip(@PathVariable("canvasId") String canvasId,
                                           @PathVariable("trackId") String trackId,
                                           @PathVariable("clipId") String clipId) {
        timelineService.deleteClip(Id.of(canvasId), Id.of(trackId), Id.of(clipId));
        return ResponseEntity.noContent().build();
    }

    private static TimelineTrackView toView(TimelineService.TrackDetail detail) {
        return TimelineTrackView.of(detail.track(), detail.clips());
    }

    private static String trackLocation(String canvasId, String trackId) {
        return ApiRoutes.CANVASES + "/" + canvasId + "/timeline/tracks/" + trackId;
    }

    private static Id optionalId(String raw) {
        return raw == null ? null : Id.of(raw);
    }

    private static <T> T parseNumber(String raw, String field, Function<String, T> parser) {
        try {
            return parser.apply(raw);
        } catch (NumberFormatException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, field);
        }
    }
}
