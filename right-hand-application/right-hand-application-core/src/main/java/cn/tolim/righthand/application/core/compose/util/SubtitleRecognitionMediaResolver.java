package cn.tolim.righthand.application.core.compose.util;

import cn.hutool.core.collection.CollectionUtil;
import cn.tolim.righthand.application.core.compose.dto.ComposeGroupDto;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import java.util.List;
import java.util.Objects;

public final class SubtitleRecognitionMediaResolver {

    private SubtitleRecognitionMediaResolver() {}

    public static List<String> resolveUrls(ComposeGroupDto group) {
        if (hasValidVoiceTrack(group)) {
            return group.getAudioUrls();
        }
        return Objects.isNull(group) || CollectionUtil.isEmpty(group.getVideoUrls()) ? List.of() : group.getVideoUrls();
    }

    public static List<Double> resolveDurations(ComposeGroupDto group) {
        if (hasValidVoiceTrack(group)) {
            return group.getAudioDurations();
        }
        return Objects.isNull(group) || CollectionUtil.isEmpty(group.getVideoDurations())
                ? List.of()
                : group.getVideoDurations();
    }

    public static String fingerprint(ComposeGroupDto group, RightHandGenRecord selectedVideo) {
        List<String> mediaUrls = resolveUrls(group);
        if (hasValidVoiceTrack(group)) {
            return TimelineMediaFingerprint.ofGroup(mediaUrls);
        }
        if (Objects.nonNull(selectedVideo) && mediaUrls.size() == 1) {
            return TimelineMediaFingerprint.of(selectedVideo.getId(), selectedVideo.getFileUrl());
        }
        return TimelineMediaFingerprint.ofGroup(mediaUrls);
    }

    private static boolean hasValidVoiceTrack(ComposeGroupDto group) {
        return Objects.nonNull(group)
                && CollectionUtil.isNotEmpty(group.getAudioUrls())
                && CollectionUtil.isNotEmpty(group.getAudioDurations())
                && group.getAudioUrls().size() == group.getAudioDurations().size();
    }
}
