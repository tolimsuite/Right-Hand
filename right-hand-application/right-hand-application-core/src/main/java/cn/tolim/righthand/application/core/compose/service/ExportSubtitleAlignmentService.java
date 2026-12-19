package cn.tolim.righthand.application.core.compose.service;

import cn.tolim.righthand.application.core.compose.dto.ComposeGroupDto;
import cn.tolim.righthand.application.core.compose.dto.timeline.TimelineSegment;
import cn.tolim.righthand.application.core.media.dto.SpeechRecognitionResult;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

public interface ExportSubtitleAlignmentService {

    boolean isEnabled();

    int countRequired(
            List<ComposeGroupDto> groups,
            List<TimelineSegment> matchedSegments,
            Map<Long, RightHandGenRecord> selectedVideos);

    default void align(
            List<ComposeGroupDto> groups,
            List<TimelineSegment> matchedSegments,
            Map<Long, RightHandGenRecord> selectedVideos,
            BiConsumer<Integer, Integer> progressCallback,
            Runnable checkpointCallback,
            Runnable heartbeatCallback) {
        align(
                groups,
                matchedSegments,
                selectedVideos,
                progressCallback,
                checkpointCallback,
                heartbeatCallback,
                Supplier::get);
    }

    void align(
            List<ComposeGroupDto> groups,
            List<TimelineSegment> matchedSegments,
            Map<Long, RightHandGenRecord> selectedVideos,
            BiConsumer<Integer, Integer> progressCallback,
            Runnable checkpointCallback,
            Runnable heartbeatCallback,
            Function<Supplier<SpeechRecognitionResult>, SpeechRecognitionResult> submissionGuard);
}
