package cn.tolim.righthand.task.media;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.media.VoiceProfile;
import cn.tolim.righthand.domain.media.VoiceProfileRepository;
import cn.tolim.righthand.domain.media.VoiceProfileStatus;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskMessage;
import cn.tolim.righthand.domain.task.TaskQueue;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.domain.task.TaskSearchCriteria;
import cn.tolim.righthand.domain.task.TaskStatusSummary;
import cn.tolim.righthand.task.error.TaskErrorCode;
import cn.tolim.righthand.task.submission.TaskSubmissionService;
import cn.tolim.righthand.task.worker.RecordingTransactionManager;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MediaTaskSubmissionServiceTest {

    private static final Id CANVAS_ID = Id.of("11111111-1111-1111-1111-111111111111");

    private final InMemoryTaskRepository repository = new InMemoryTaskRepository();
    private final RecordingTaskQueue queue = new RecordingTaskQueue();
    private final InMemoryVoiceProfileRepository profiles = new InMemoryVoiceProfileRepository();
    private final RecordingTransactionManager transactionManager = new RecordingTransactionManager();
    private final MediaTaskSubmissionService service = service();

    private MediaTaskSubmissionService service() {
        TaskSubmissionService submissions = new TaskSubmissionService(repository, queue);
        submissions.useTransactions(transactionManager);
        return new MediaTaskSubmissionService(submissions, profiles);
    }

    @Test
    void storesTheRoutingKeysAndEnqueuesTheMediaTask() {
        Task task = service.submit(new MediaTaskSubmission(CANVAS_ID, "image", "a red fox", "flux-1",
                Map.of("estimatedCost", "1.20", "kind", "agent", "capability", "llm"), false));

        assertEquals(TaskStatus.PENDING, task.status());
        assertEquals(0L, task.canvasVersion());
        assertEquals("flux-1", task.modelId());
        assertNull(task.providerId());
        assertEquals(Map.of("kind", "media", "capability", "image", "estimatedCost", "1.20"), task.options());
        assertEquals(List.of(task.taskId()), queue.enqueued());
        assertEquals(task, repository.findById(task.taskId()).orElseThrow());
    }

    @Test
    void routesAsyncVideoSubmissionsToTheProviderHostedKind() {
        Task task = service.submit(new MediaTaskSubmission(CANVAS_ID, "video", "a wave", null,
                Map.of("estimatedCost", "2.00"), true));

        assertEquals("media-async", task.options().get("kind"));
        assertEquals("video", task.options().get("capability"));
    }

    @Test
    void rejectsAsyncForACapabilityWithoutProviderHostedJobs() {
        BizException exception = assertThrows(BizException.class,
                () -> service.submit(new MediaTaskSubmission(CANVAS_ID, "image", "a wave", null,
                        Map.of("estimatedCost", "1.00"), true)));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        assertEquals(List.of(), queue.enqueued());
    }

    @Test
    void rejectsTheLlmCapability() {
        BizException exception = assertThrows(BizException.class,
                () -> service.submit(new MediaTaskSubmission(CANVAS_ID, "llm", "a chat", null,
                        Map.of("estimatedCost", "1.00"), false)));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        assertEquals(List.of(), queue.enqueued());
    }

    @Test
    void rejectsAnUnknownCapability() {
        BizException exception = assertThrows(BizException.class,
                () -> service.submit(new MediaTaskSubmission(CANVAS_ID, "voice", "a tone", null,
                        Map.of("estimatedCost", "1.00"), false)));

        assertEquals(CommunalErrorCode.INVALID_ENUM_CODE, exception.errorCode());
        assertEquals(List.of(), queue.enqueued());
    }

    @Test
    void acceptsTheSynchronousAudioCapability() {
        Task task = service.submit(new MediaTaskSubmission(CANVAS_ID, "audio", "read this aloud", "tts-1",
                Map.of("estimatedCost", "0.30", "voice", "alloy"), false));

        assertEquals(Map.of("kind", "media", "capability", "audio", "estimatedCost", "0.30", "voice", "alloy"),
                task.options());
        assertEquals("tts-1", task.modelId());
        assertEquals(List.of(task.taskId()), queue.enqueued());
    }

    @Test
    void rejectsAsyncAudioSubmission() {
        BizException exception = assertThrows(BizException.class,
                () -> service.submit(new MediaTaskSubmission(CANVAS_ID, "audio", "read this aloud", null,
                        Map.of("estimatedCost", "0.30"), true)));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        assertEquals(List.of(), queue.enqueued());
    }

    @Test
    void rejectsAMissingEstimate() {
        BizException exception = assertThrows(BizException.class,
                () -> service.submit(new MediaTaskSubmission(CANVAS_ID, "image", "a red fox", null,
                        Map.of(), false)));

        assertEquals(TaskErrorCode.INVALID_ESTIMATE, exception.errorCode());
        assertEquals(List.of(), queue.enqueued());
    }

    @Test
    void rejectsANegativeEstimate() {
        BizException exception = assertThrows(BizException.class,
                () -> service.submit(new MediaTaskSubmission(CANVAS_ID, "image", "a red fox", null,
                        Map.of("estimatedCost", "-1.00"), false)));

        assertEquals(TaskErrorCode.INVALID_ESTIMATE, exception.errorCode());
        assertEquals(List.of(), queue.enqueued());
    }

    @Test
    void rejectsASecondActiveTaskOnTheSameCanvas() {
        repository.save(new Task(Id.generate(), CANVAS_ID, 0L, "already running", null, null,
                Map.of("estimatedCost", "1.00"), TaskStatus.RUNNING, null, null, 0, Instant.now()));

        BizException exception = assertThrows(BizException.class,
                () -> service.submit(new MediaTaskSubmission(CANVAS_ID, "image", "a red fox", null,
                        Map.of("estimatedCost", "1.00"), false)));

        assertEquals(CommunalErrorCode.CONFLICT, exception.errorCode());
        assertEquals(List.of(), queue.enqueued());
    }

    @Test
    void resolvesTheVoiceProfileVoiceIdIntoTheTask() {
        VoiceProfile profile = profiles.store(new VoiceProfile(Id.generate(), "Narrator", "openai", "tts-1",
                "alloy", null, VoiceProfileStatus.READY, Instant.now()));

        Task task = service.submit(new MediaTaskSubmission(CANVAS_ID, "audio", "read this aloud", "tts-1",
                Map.of("estimatedCost", "0.30", "voiceProfileId", profile.voiceProfileId().value()), false));

        assertEquals("alloy", task.options().get("voice"));
        assertEquals(profile.voiceProfileId().value(), task.options().get("voiceProfileId"));
    }

    @Test
    void prefersAnExplicitVoiceOverTheProfile() {
        VoiceProfile profile = profiles.store(new VoiceProfile(Id.generate(), "Narrator", "openai", "tts-1",
                "alloy", null, VoiceProfileStatus.READY, Instant.now()));

        Task task = service.submit(new MediaTaskSubmission(CANVAS_ID, "audio", "read this aloud", "tts-1",
                Map.of("estimatedCost", "0.30", "voice", "nova",
                        "voiceProfileId", profile.voiceProfileId().value()), false));

        assertEquals("nova", task.options().get("voice"));
    }

    @Test
    void rejectsAVoiceProfileWithoutAProviderVoiceId() {
        VoiceProfile profile = profiles.store(new VoiceProfile(Id.generate(), "Narrator", "openai", "tts-1",
                null, null, VoiceProfileStatus.READY, Instant.now()));

        BizException exception = assertThrows(BizException.class,
                () -> service.submit(new MediaTaskSubmission(CANVAS_ID, "audio", "read this aloud", "tts-1",
                        Map.of("estimatedCost", "0.30", "voiceProfileId", profile.voiceProfileId().value()), false)));

        assertEquals(TaskErrorCode.VOICE_PROFILE_UNRESOLVED, exception.errorCode());
        assertEquals(List.of(), queue.enqueued());
    }

    @Test
    void rejectsADisabledVoiceProfile() {
        VoiceProfile profile = profiles.store(new VoiceProfile(Id.generate(), "Narrator", "openai", "tts-1",
                "alloy", null, VoiceProfileStatus.DISABLED, Instant.now()));

        BizException exception = assertThrows(BizException.class,
                () -> service.submit(new MediaTaskSubmission(CANVAS_ID, "audio", "read this aloud", "tts-1",
                        Map.of("estimatedCost", "0.30", "voiceProfileId", profile.voiceProfileId().value()), false)));

        assertEquals(TaskErrorCode.VOICE_PROFILE_UNAVAILABLE, exception.errorCode());
    }

    @Test
    void rejectsAMissingVoiceProfile() {
        BizException exception = assertThrows(BizException.class,
                () -> service.submit(new MediaTaskSubmission(CANVAS_ID, "audio", "read this aloud", "tts-1",
                        Map.of("estimatedCost", "0.30", "voiceProfileId", Id.generate().value()), false)));

        assertEquals(TaskErrorCode.VOICE_PROFILE_UNAVAILABLE, exception.errorCode());
    }

    @Test
    void rejectsVoiceProfilesForNonAudioCapabilities() {
        BizException exception = assertThrows(BizException.class,
                () -> service.submit(new MediaTaskSubmission(CANVAS_ID, "image", "a red fox", null,
                        Map.of("estimatedCost", "0.30", "voiceProfileId", Id.generate().value()), false)));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
    }

    private static final class InMemoryVoiceProfileRepository implements VoiceProfileRepository {

        private final Map<Id, VoiceProfile> profiles = new LinkedHashMap<>();

        VoiceProfile store(VoiceProfile profile) {
            profiles.put(profile.voiceProfileId(), profile);
            return profile;
        }

        @Override
        public void save(VoiceProfile profile) {
            profiles.put(profile.voiceProfileId(), profile);
        }

        @Override
        public Optional<VoiceProfile> findById(Id voiceProfileId) {
            return Optional.ofNullable(profiles.get(voiceProfileId));
        }

        @Override
        public List<VoiceProfile> findAll(int limit, int offset) {
            throw new UnsupportedOperationException("findAll is not used by submission");
        }

        @Override
        public long count() {
            return profiles.size();
        }

        @Override
        public boolean delete(Id voiceProfileId) {
            return profiles.remove(voiceProfileId) != null;
        }
    }

    private static final class InMemoryTaskRepository implements TaskRepository {

        private final Map<Id, Task> tasks = new LinkedHashMap<>();

        @Override
        public Optional<Task> findById(Id taskId) {
            return Optional.ofNullable(tasks.get(taskId));
        }

        @Override
        public List<Task> findActiveByCanvas(Id canvasId) {
            return tasks.values().stream()
                    .filter(task -> task.canvasId().equals(canvasId))
                    .filter(task -> task.status() != TaskStatus.SUCCEEDED && task.status() != TaskStatus.FAILED
                            && task.status() != TaskStatus.CANCELLED)
                    .toList();
        }

        @Override
        public PageResponse<Task> search(TaskSearchCriteria criteria, PageRequest page) {
            throw new UnsupportedOperationException("search is not used by submission");
        }

        @Override
        public TaskStatusSummary summarize(Id canvasId) {
            throw new UnsupportedOperationException("summarize is not used by submission");
        }

        @Override
        public void save(Task task) {
            tasks.put(task.taskId(), task);
        }
    }

    private static final class RecordingTaskQueue implements TaskQueue {

        private final List<Id> enqueued = new ArrayList<>();

        @Override
        public void enqueue(Id taskId) {
            enqueued.add(taskId);
        }

        @Override
        public Optional<TaskMessage> poll() {
            return Optional.empty();
        }

        @Override
        public void acknowledge(TaskMessage message) {
        }

        List<Id> enqueued() {
            return List.copyOf(enqueued);
        }
    }
}
