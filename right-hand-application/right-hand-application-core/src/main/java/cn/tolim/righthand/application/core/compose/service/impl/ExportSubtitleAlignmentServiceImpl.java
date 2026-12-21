package cn.tolim.righthand.application.core.compose.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.compose.domain.TimedSubtitleCue;
import cn.tolim.righthand.application.core.compose.dto.ComposeGroupDto;
import cn.tolim.righthand.application.core.compose.dto.timeline.TimelineSegment;
import cn.tolim.righthand.application.core.compose.dto.timeline.TimelineSubtitleItem;
import cn.tolim.righthand.application.core.compose.enums.SubtitleRecognitionStatus;
import cn.tolim.righthand.application.core.compose.service.ExportSubtitleAlignmentService;
import cn.tolim.righthand.application.core.compose.util.SubtitleDialogueFingerprint;
import cn.tolim.righthand.application.core.compose.util.SubtitleRecognitionMediaResolver;
import cn.tolim.righthand.application.core.compose.util.SubtitleSpeakerMatcher;
import cn.tolim.righthand.application.core.media.dto.SpeechRecognitionResult;
import cn.tolim.righthand.application.core.media.provider.SpeechRecognitionClient;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.voice.util.DialogueSubtitleFormatter;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExportSubtitleAlignmentServiceImpl implements ExportSubtitleAlignmentService {

    private static final String ASR_SOURCE = "ASR";
    private static final String DEFAULT_ERROR = "字幕生成失败";

    private final List<SpeechRecognitionClient> speechRecognitionClients;

    @Override
    public boolean isEnabled() {
        return Objects.nonNull(resolveEnabledClient());
    }

    @Override
    public int countRequired(
            List<ComposeGroupDto> groups,
            List<TimelineSegment> matchedSegments,
            Map<Long, RightHandGenRecord> selectedVideos) {
        if (CollectionUtil.isEmpty(groups)) {
            return 0;
        }
        int count = 0;
        for (int index = 0; index < groups.size(); index++) {
            AlignmentDecision decision = evaluate(
                    groups.get(index),
                    matchedSegment(matchedSegments, index),
                    selectedVideos,
                    providerCodeForCheckpoint());
            if (Objects.equals(decision, AlignmentDecision.REQUIRED)) {
                count++;
            }
        }
        return count;
    }

    @Override
    public void align(
            List<ComposeGroupDto> groups,
            List<TimelineSegment> matchedSegments,
            Map<Long, RightHandGenRecord> selectedVideos,
            BiConsumer<Integer, Integer> progressCallback,
            Runnable checkpointCallback,
            Runnable heartbeatCallback,
            Function<Supplier<SpeechRecognitionResult>, SpeechRecognitionResult> submissionGuard) {
        SpeechRecognitionClient client = resolveEnabledClient();
        if (Objects.isNull(client)) {
            log.error(
                    Messages.get("log.application_core.compose.service.impl.export_subtitle_alignment_service_impl.1"));
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.export_subtitle_alignment_service_impl.1"));
        }
        if (CollectionUtil.isEmpty(groups)) {
            return;
        }

        List<AlignmentDecision> decisions = new ArrayList<>(groups.size());
        int total = 0;
        int completed = 0;
        for (int index = 0; index < groups.size(); index++) {
            AlignmentDecision decision = evaluate(
                    groups.get(index), matchedSegment(matchedSegments, index), selectedVideos, client.providerCode());
            decisions.add(decision);
            if (!Objects.equals(decision, AlignmentDecision.SKIPPED)) {
                total++;
            }
            if (Objects.equals(decision, AlignmentDecision.REUSABLE)) {
                completed++;
            }
        }
        notifyProgress(progressCallback, completed, total);

        for (int index = 0; index < groups.size(); index++) {
            if (!Objects.equals(decisions.get(index), AlignmentDecision.REQUIRED)) {
                continue;
            }
            ComposeGroupDto group = groups.get(index);
            TimelineSegment segment = matchedSegment(matchedSegments, index);
            String mediaFingerprint = currentFingerprint(group, selectedVideos);
            try {
                markProcessing(group, segment, client.providerCode(), mediaFingerprint);
                runCheckpoint(checkpointCallback);
                alignGroup(group, segment, selectedVideos, client, heartbeatCallback, submissionGuard);
                runCheckpoint(checkpointCallback);
            } catch (RuntimeException ex) {
                String failureReason = shortError(ex);
                markFailed(group, segment, client.providerCode(), mediaFingerprint, failureReason);
                safeCheckpoint(checkpointCallback, group, index);
                log.error(
                        Messages.get(
                                "log.application_core.compose.service.impl.export_subtitle_alignment_service_impl.2",
                                group.getStoryboardId(),
                                index,
                                client.providerCode(),
                                ex.getMessage()),
                        ex);
                throw new ServiceException(groupFailureMessage(index, failureReason));
            }
            completed++;
            notifyProgress(progressCallback, completed, total);
        }
    }

    private AlignmentDecision evaluate(
            ComposeGroupDto group,
            TimelineSegment segment,
            Map<Long, RightHandGenRecord> selectedVideos,
            String providerCode) {
        if (Objects.isNull(group) || isHidden(segment)) {
            return AlignmentDecision.SKIPPED;
        }
        List<String> mediaUrls = SubtitleRecognitionMediaResolver.resolveUrls(group);
        List<Double> mediaDurations = SubtitleRecognitionMediaResolver.resolveDurations(group);
        if (CollectionUtil.isEmpty(mediaUrls)
                || CollectionUtil.isEmpty(mediaDurations)
                || mediaUrls.size() != mediaDurations.size()) {
            return AlignmentDecision.SKIPPED;
        }

        String formattedDialogue = DialogueSubtitleFormatter.format(group.getSubtitle());
        if (StrUtil.isBlank(formattedDialogue)) {
            clearNoDialogue(group, segment);
            return AlignmentDecision.SKIPPED;
        }
        group.setSubtitle(formattedDialogue);

        String mediaFingerprint = currentFingerprint(group, selectedVideos);
        TimelineSubtitleItem timelineSubtitle = Objects.isNull(segment) ? null : segment.getSubtitle();
        boolean textFallbackReusable = Objects.nonNull(timelineSubtitle)
                && Objects.equals(timelineSubtitle.getRecognitionStatus(), SubtitleRecognitionStatus.TEXT_FALLBACK)
                && StrUtil.isNotBlank(mediaFingerprint)
                && Objects.equals(mediaFingerprint, timelineSubtitle.getSourceMediaFingerprint())
                && Objects.equals(
                        dialogueFingerprint(formattedDialogue), timelineSubtitle.getSourceDialogueFingerprint())
                && Objects.equals(providerCode, timelineSubtitle.getRecognitionProvider());
        if (textFallbackReusable) {
            group.setSubtitleCues(null);
            group.setSubtitleSourceMediaFingerprint(mediaFingerprint);
            writeTimelineSubtitle(segment, formattedDialogue, null, mediaFingerprint);
            return AlignmentDecision.REUSABLE;
        }
        boolean cuesReusable = CollectionUtil.isNotEmpty(group.getSubtitleCues())
                && StrUtil.isNotBlank(mediaFingerprint)
                && Objects.equals(mediaFingerprint, group.getSubtitleSourceMediaFingerprint());
        if (cuesReusable
                && reuseExistingCues(
                        group, segment, formattedDialogue, mediaFingerprint, providerCode, mediaDurations)) {
            return AlignmentDecision.REUSABLE;
        }

        if (Objects.isNull(segment)) {
            log.error(Messages.get(
                    "log.application_core.compose.service.impl.export_subtitle_alignment_service_impl.3",
                    group.getStoryboardId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.export_subtitle_alignment_service_impl.2"));
        }
        clearTimedAlignment(group, segment.getSubtitle());
        return AlignmentDecision.REQUIRED;
    }

    private boolean reuseExistingCues(
            ComposeGroupDto group,
            TimelineSegment segment,
            String dialogue,
            String mediaFingerprint,
            String providerCode,
            List<Double> mediaDurations) {
        List<TimedSubtitleCue> cues = group.getSubtitleCues();
        boolean asrCues = cues.stream()
                .filter(Objects::nonNull)
                .allMatch(cue -> ASR_SOURCE.equalsIgnoreCase(StrUtil.blankToDefault(cue.getSource(), "")));
        String dialogueFingerprint = dialogueFingerprint(dialogue);
        TimelineSubtitleItem subtitle = Objects.isNull(segment) ? null : segment.getSubtitle();

        if (asrCues) {
            List<TimedSubtitleCue> rematched =
                    SubtitleSpeakerMatcher.match(cues, dialogue, sumDurations(mediaDurations));
            if (CollectionUtil.isEmpty(rematched)) {
                return false;
            }
            cues = rematched;
            group.setSubtitleCues(rematched);
        }

        writeTimelineSubtitle(segment, dialogue, cues, mediaFingerprint);
        subtitle = Objects.isNull(segment) ? null : segment.getSubtitle();
        if (Objects.nonNull(subtitle)) {
            if (asrCues) {
                subtitle.setSourceDialogueFingerprint(dialogueFingerprint);
                subtitle.setRecognitionStatus(SubtitleRecognitionStatus.COMPLETED);
                subtitle.setRecognitionProvider(
                        StrUtil.blankToDefault(subtitle.getRecognitionProvider(), providerCode));
                subtitle.setRecognitionUpdatedAt(DateUtil.now());
                subtitle.setRecognitionError(null);
            } else {
                clearRecognitionMetadata(subtitle);
            }
        }
        return true;
    }

    private void alignGroup(
            ComposeGroupDto group,
            TimelineSegment segment,
            Map<Long, RightHandGenRecord> selectedVideos,
            SpeechRecognitionClient client,
            Runnable heartbeatCallback,
            Function<Supplier<SpeechRecognitionResult>, SpeechRecognitionResult> submissionGuard) {
        List<String> mediaUrls = SubtitleRecognitionMediaResolver.resolveUrls(group);
        List<Double> mediaDurations = SubtitleRecognitionMediaResolver.resolveDurations(group);
        List<TimedSubtitleCue> rawCues = new ArrayList<>();
        double mediaOffset = 0D;
        for (int index = 0; index < mediaUrls.size(); index++) {
            String mediaUrl = mediaUrls.get(index);
            Supplier<SpeechRecognitionResult> providerCall = () -> client.recognize(mediaUrl, heartbeatCallback);
            SpeechRecognitionResult result =
                    Objects.isNull(submissionGuard) ? providerCall.get() : submissionGuard.apply(providerCall);
            if (Objects.isNull(result)) {
                log.error(Messages.get(
                        "log.application_core.compose.service.impl.export_subtitle_alignment_service_impl.4",
                        group.getStoryboardId(),
                        index));
                throw new ServiceException(Messages.get(
                        "error.application_core.compose.service.impl.export_subtitle_alignment_service_impl.3"));
            }
            if (CollectionUtil.isEmpty(result.getCues())) {
                log.warn(Messages.get(
                        "log.application_core.compose.service.impl.export_subtitle_alignment_service_impl.5",
                        group.getStoryboardId(),
                        index));
                mediaOffset += mediaDurations.get(index);
                continue;
            }
            appendWithOffset(rawCues, result.getCues(), mediaOffset);
            mediaOffset += mediaDurations.get(index);
        }

        if (CollectionUtil.isEmpty(rawCues)) {
            fallbackToTextTiming(group, segment, currentFingerprint(group, selectedVideos), client.providerCode());
            return;
        }

        List<TimedSubtitleCue> matchedCues = SubtitleSpeakerMatcher.match(rawCues, group.getSubtitle(), mediaOffset);
        if (CollectionUtil.isEmpty(matchedCues)) {
            log.warn(Messages.get(
                    "log.application_core.compose.service.impl.export_subtitle_alignment_service_impl.6",
                    group.getStoryboardId()));
            fallbackToTextTiming(group, segment, currentFingerprint(group, selectedVideos), client.providerCode());
            return;
        }

        String mediaFingerprint = currentFingerprint(group, selectedVideos);
        group.setSubtitleCues(matchedCues);
        group.setSubtitleSourceMediaFingerprint(mediaFingerprint);
        writeTimelineSubtitle(segment, group.getSubtitle(), matchedCues, mediaFingerprint);
        TimelineSubtitleItem subtitle = segment.getSubtitle();
        subtitle.setSourceDialogueFingerprint(dialogueFingerprint(group.getSubtitle()));
        subtitle.setRecognitionStatus(SubtitleRecognitionStatus.COMPLETED);
        subtitle.setRecognitionProvider(client.providerCode());
        subtitle.setRecognitionUpdatedAt(DateUtil.now());
        subtitle.setRecognitionError(null);
    }

    private void fallbackToTextTiming(
            ComposeGroupDto group, TimelineSegment segment, String mediaFingerprint, String providerCode) {
        clearTimedAlignment(group, segment.getSubtitle());
        group.setSubtitleSourceMediaFingerprint(mediaFingerprint);
        writeTimelineSubtitle(segment, group.getSubtitle(), null, mediaFingerprint);
        TimelineSubtitleItem subtitle = ensureSubtitle(segment);
        subtitle.setSourceDialogueFingerprint(dialogueFingerprint(group.getSubtitle()));
        subtitle.setRecognitionStatus(SubtitleRecognitionStatus.TEXT_FALLBACK);
        subtitle.setRecognitionProvider(providerCode);
        subtitle.setRecognitionUpdatedAt(DateUtil.now());
        subtitle.setRecognitionError(null);
    }

    private void appendWithOffset(List<TimedSubtitleCue> target, List<TimedSubtitleCue> source, double offset) {
        for (TimedSubtitleCue cue : source) {
            if (Objects.isNull(cue) || Objects.isNull(cue.getStartSeconds()) || Objects.isNull(cue.getEndSeconds())) {
                continue;
            }
            TimedSubtitleCue shifted = new TimedSubtitleCue();
            shifted.setStartSeconds(cue.getStartSeconds() + offset);
            shifted.setEndSeconds(cue.getEndSeconds() + offset);
            shifted.setSpeaker(cue.getSpeaker());
            shifted.setText(cue.getText());
            shifted.setSource(cue.getSource());
            target.add(shifted);
        }
    }

    private void markProcessing(
            ComposeGroupDto group, TimelineSegment segment, String providerCode, String mediaFingerprint) {
        clearTimedAlignment(group, segment.getSubtitle());
        TimelineSubtitleItem subtitle = ensureSubtitle(segment);
        subtitle.setText(group.getSubtitle());
        subtitle.setShow(true);
        subtitle.setSourceMediaFingerprint(mediaFingerprint);
        subtitle.setSourceDialogueFingerprint(dialogueFingerprint(group.getSubtitle()));
        subtitle.setRecognitionStatus(SubtitleRecognitionStatus.PROCESSING);
        subtitle.setRecognitionProvider(providerCode);
        subtitle.setRecognitionUpdatedAt(DateUtil.now());
        subtitle.setRecognitionError(null);
    }

    private void markFailed(
            ComposeGroupDto group,
            TimelineSegment segment,
            String providerCode,
            String mediaFingerprint,
            String error) {
        if (Objects.isNull(segment)) {
            return;
        }
        clearTimedAlignment(group, segment.getSubtitle());
        TimelineSubtitleItem subtitle = ensureSubtitle(segment);
        subtitle.setText(group.getSubtitle());
        subtitle.setSourceMediaFingerprint(mediaFingerprint);
        subtitle.setSourceDialogueFingerprint(dialogueFingerprint(group.getSubtitle()));
        subtitle.setRecognitionStatus(SubtitleRecognitionStatus.FAILED);
        subtitle.setRecognitionProvider(providerCode);
        subtitle.setRecognitionUpdatedAt(DateUtil.now());
        subtitle.setRecognitionError(error);
    }

    private void writeTimelineSubtitle(
            TimelineSegment segment, String text, List<TimedSubtitleCue> cues, String fingerprint) {
        if (Objects.isNull(segment)) {
            return;
        }
        TimelineSubtitleItem subtitle = ensureSubtitle(segment);
        subtitle.setText(text);
        subtitle.setShow(true);
        subtitle.setCues(cues);
        subtitle.setSourceMediaFingerprint(fingerprint);
    }

    private void clearNoDialogue(ComposeGroupDto group, TimelineSegment segment) {
        group.setSubtitle(null);
        TimelineSubtitleItem subtitle = Objects.isNull(segment) ? null : segment.getSubtitle();
        clearTimedAlignment(group, subtitle);
        if (Objects.nonNull(subtitle)) {
            subtitle.setText(null);
        }
    }

    private void clearTimedAlignment(ComposeGroupDto group, TimelineSubtitleItem subtitle) {
        group.setSubtitleCues(null);
        group.setSubtitleSourceMediaFingerprint(null);
        if (Objects.isNull(subtitle)) {
            return;
        }
        subtitle.setCues(null);
        subtitle.setSourceMediaFingerprint(null);
        subtitle.setSourceDialogueFingerprint(null);
        clearRecognitionMetadata(subtitle);
    }

    private void clearRecognitionMetadata(TimelineSubtitleItem subtitle) {
        subtitle.setRecognitionStatus(null);
        subtitle.setRecognitionProvider(null);
        subtitle.setRecognitionUpdatedAt(null);
        subtitle.setRecognitionError(null);
        subtitle.setSourceDialogueFingerprint(null);
    }

    private String currentFingerprint(ComposeGroupDto group, Map<Long, RightHandGenRecord> selectedVideos) {
        RightHandGenRecord selected = Objects.isNull(group.getStoryboardId()) || Objects.isNull(selectedVideos)
                ? null
                : selectedVideos.get(group.getStoryboardId());
        return SubtitleRecognitionMediaResolver.fingerprint(group, selected);
    }

    private String dialogueFingerprint(String dialogue) {
        return SubtitleDialogueFingerprint.of(dialogue);
    }

    private double sumDurations(List<Double> durations) {
        return durations.stream()
                .filter(Objects::nonNull)
                .mapToDouble(Double::doubleValue)
                .sum();
    }

    private boolean isHidden(TimelineSegment segment) {
        return Objects.nonNull(segment)
                && Objects.nonNull(segment.getSubtitle())
                && Boolean.FALSE.equals(segment.getSubtitle().getShow());
    }

    private TimelineSubtitleItem ensureSubtitle(TimelineSegment segment) {
        TimelineSubtitleItem subtitle = segment.getSubtitle();
        if (Objects.isNull(subtitle)) {
            subtitle = new TimelineSubtitleItem();
            segment.setSubtitle(subtitle);
        }
        return subtitle;
    }

    private TimelineSegment matchedSegment(List<TimelineSegment> segments, int index) {
        return CollectionUtil.isEmpty(segments) || index >= segments.size() ? null : segments.get(index);
    }

    private String providerCodeForCheckpoint() {
        SpeechRecognitionClient client = resolveEnabledClient();
        return Objects.isNull(client) ? null : client.providerCode();
    }

    private SpeechRecognitionClient resolveEnabledClient() {
        if (CollectionUtil.isEmpty(speechRecognitionClients)) {
            return null;
        }
        return speechRecognitionClients.stream()
                .filter(SpeechRecognitionClient::isEnabled)
                .findFirst()
                .orElse(null);
    }

    private void notifyProgress(BiConsumer<Integer, Integer> progressCallback, int completed, int total) {
        if (Objects.nonNull(progressCallback) && total > 0) {
            progressCallback.accept(completed, total);
        }
    }

    private void runCheckpoint(Runnable checkpointCallback) {
        if (Objects.nonNull(checkpointCallback)) {
            checkpointCallback.run();
        }
    }

    private void safeCheckpoint(Runnable checkpointCallback, ComposeGroupDto group, int groupIndex) {
        try {
            runCheckpoint(checkpointCallback);
        } catch (RuntimeException checkpointEx) {
            log.error(
                    Messages.get(
                            "log.application_core.compose.service.impl.export_subtitle_alignment_service_impl.7",
                            group.getStoryboardId(),
                            groupIndex),
                    checkpointEx);
        }
    }

    private String shortError(RuntimeException ex) {
        String message = ex instanceof ServiceException ? ex.getMessage() : null;
        return StrUtil.isNotBlank(message) && message.length() <= 12 ? message : DEFAULT_ERROR;
    }

    private String groupFailureMessage(int groupIndex, String failureReason) {
        String prefix = "第" + (groupIndex + 1) + "镜";
        String message = prefix + StrUtil.blankToDefault(failureReason, DEFAULT_ERROR);
        return message.length() <= 12 ? message : prefix + DEFAULT_ERROR;
    }

    private enum AlignmentDecision {
        SKIPPED,
        REUSABLE,
        REQUIRED
    }
}
