package cn.tolim.righthand.task.media;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.media.VoiceProfile;
import cn.tolim.righthand.domain.media.VoiceProfileRepository;
import cn.tolim.righthand.domain.media.VoiceProfileStatus;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.task.approval.ApprovalExecutionService;
import cn.tolim.righthand.task.error.TaskErrorCode;
import cn.tolim.righthand.task.submission.TaskSubmission;
import cn.tolim.righthand.task.submission.TaskSubmissionService;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

public final class MediaTaskSubmissionService {

    private static final long MEDIA_CANVAS_VERSION = 0L;
    private static final String VOICE_PROFILE_OPTION = "voiceProfileId";
    private static final String VOICE_OPTION = "voice";

    private final TaskSubmissionService submissionService;
    private final VoiceProfileRepository voiceProfileRepository;

    public MediaTaskSubmissionService(TaskSubmissionService submissionService,
                                      VoiceProfileRepository voiceProfileRepository) {
        this.submissionService = Validate.notNull(submissionService, "submissionService");
        this.voiceProfileRepository = Validate.notNull(voiceProfileRepository, "voiceProfileRepository");
    }

    public Task submit(MediaTaskSubmission submission) {
        Validate.notNull(submission, "submission");
        ChannelCapability capability = requireMediaCapability(submission.capability());
        if (submission.async()) {
            Validate.isTrue(MediaTaskService.supportsAsync(capability), CommunalErrorCode.INVALID_ARGUMENT, "async");
        }
        Map<String, Object> options = resolveVoiceProfile(capability,
                options(capability, submission.options(), submission.async()));
        requireValidEstimate(submission, options);
        return submissionService.submit(new TaskSubmission(submission.canvasId(), MEDIA_CANVAS_VERSION,
                submission.prompt(), null, submission.modelId(), options));
    }

    private static ChannelCapability requireMediaCapability(String code) {
        ChannelCapability capability = ChannelCapability.fromCode(code);
        // A media request must not be routable to the LLM agent path.
        Validate.isTrue(capability != ChannelCapability.LLM, CommunalErrorCode.INVALID_ARGUMENT, "capability");
        return capability;
    }

    private static Map<String, Object> options(ChannelCapability capability, Map<String, Object> requested,
                                               boolean async) {
        Map<String, Object> options = new LinkedHashMap<>();
        if (requested != null) {
            options.putAll(requested);
        }
        // Routing keys are authoritative: a caller cannot turn a media task into another kind or capability.
        options.put(MediaTaskService.KIND_OPTION, async ? MediaTaskService.MEDIA_ASYNC_KIND
                : MediaTaskService.MEDIA_KIND);
        options.put(MediaTaskService.CAPABILITY_OPTION, capability.code());
        return options;
    }

    private Map<String, Object> resolveVoiceProfile(ChannelCapability capability, Map<String, Object> options) {
        Object raw = options.get(VOICE_PROFILE_OPTION);
        if (raw == null) {
            return options;
        }
        Validate.isTrue(capability == ChannelCapability.AUDIO,
                CommunalErrorCode.INVALID_ARGUMENT, VOICE_PROFILE_OPTION);
        Id profileId = Id.of(String.valueOf(raw));
        VoiceProfile profile = voiceProfileRepository.findById(profileId)
                .orElseThrow(() -> new BizException(TaskErrorCode.VOICE_PROFILE_UNAVAILABLE, profileId.value()));
        if (profile.status() == VoiceProfileStatus.DISABLED) {
            throw new BizException(TaskErrorCode.VOICE_PROFILE_UNAVAILABLE, profileId.value());
        }
        String voiceId = profile.voiceId();
        if (voiceId == null || voiceId.isBlank()) {
            throw new BizException(TaskErrorCode.VOICE_PROFILE_UNRESOLVED, profileId.value());
        }
        Map<String, Object> resolved = new LinkedHashMap<>(options);
        resolved.putIfAbsent(VOICE_OPTION, voiceId);
        return resolved;
    }

    private static void requireValidEstimate(MediaTaskSubmission submission, Map<String, Object> options) {
        // The worker reserves the estimate before dispatch, where an invalid estimate strands the queue message.
        Task probe = new Task(Id.generate(), submission.canvasId(), MEDIA_CANVAS_VERSION, submission.prompt(), null,
                submission.modelId(), options, TaskStatus.PENDING, null, null, 0, Instant.now());
        ApprovalExecutionService.estimateOf(probe);
    }
}
