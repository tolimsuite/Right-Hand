package cn.tolim.righthand.task.history;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.domain.task.TaskSearchCriteria;
import cn.tolim.righthand.domain.task.TaskStatusSummary;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CreationHistoryServiceTest {

    private static final Id CANVAS_ID = Id.of("33333333-3333-3333-3333-333333333333");

    private final FakeTaskRepository tasks = new FakeTaskRepository();
    private final FakeAssetRepository assets = new FakeAssetRepository();
    private final CreationHistoryService service = new CreationHistoryService(tasks, assets);

    @Test
    void mergesTasksAndAssetsNewestFirst() {
        Task olderTask = task("first prompt", Instant.parse("2026-12-11T10:00:00Z"));
        MediaAsset newerAsset = asset("image/png", Instant.parse("2026-12-11T12:00:00Z"));
        Task newestTask = task("last prompt", Instant.parse("2026-12-11T13:00:00Z"));
        tasks.add(olderTask);
        tasks.add(newestTask);
        assets.add(newerAsset);

        List<CreationHistoryEntry> entries = service.timeline(CANVAS_ID, 10);

        assertEquals(3, entries.size());
        assertEquals(CreationHistoryType.TASK, entries.get(0).type());
        assertEquals(newestTask.taskId().value(), entries.get(0).refId());
        assertEquals("last prompt", entries.get(0).summary());
        assertEquals(CreationHistoryType.ASSET, entries.get(1).type());
        assertEquals(newerAsset.assetId().value(), entries.get(1).refId());
        assertEquals("image/png", entries.get(1).summary());
        assertEquals(olderTask.taskId().value(), entries.get(2).refId());
    }

    @Test
    void keepsOnlyTheRequestedNumberOfEntries() {
        for (int index = 0; index < 5; index++) {
            tasks.add(task("prompt-" + index, Instant.parse("2026-12-11T10:00:00Z").plusSeconds(index)));
        }
        assets.add(asset("image/png", Instant.parse("2026-12-11T11:00:00Z")));

        List<CreationHistoryEntry> entries = service.timeline(CANVAS_ID, 3);

        assertEquals(3, entries.size());
        assertEquals(3, tasks.requestedPage.size());
    }

    @Test
    void truncatesLongTaskPrompts() {
        String prompt = "x".repeat(400);
        tasks.add(task(prompt, Instant.parse("2026-12-11T10:00:00Z")));

        List<CreationHistoryEntry> entries = service.timeline(CANVAS_ID, 10);

        assertEquals(160, entries.getFirst().summary().length());
    }

    @Test
    void returnsAnEmptyTimelineWithoutTasksOrAssets() {
        assertEquals(List.of(), service.timeline(CANVAS_ID, 10));
    }

    @Test
    void ordersEntriesCreatedAtTheSameInstantDeterministically() {
        Instant at = Instant.parse("2026-12-11T10:00:00Z");
        Id taskId = Id.of("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        Id assetId = Id.of("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
        tasks.add(new Task(taskId, CANVAS_ID, 0, "prompt", null, null, Map.of(), TaskStatus.PENDING, null,
                null, 0, at));
        assets.add(new MediaAsset(assetId, null, CANVAS_ID, "file:///assets/a.png", "image/png", 1L,
                null, null, null, null, at));

        List<CreationHistoryEntry> entries = service.timeline(CANVAS_ID, 10);

        assertEquals(List.of(taskId.value(), assetId.value()),
                entries.stream().map(CreationHistoryEntry::refId).toList());
        assertEquals(List.of(CreationHistoryType.TASK, CreationHistoryType.ASSET),
                entries.stream().map(CreationHistoryEntry::type).toList());
    }

    @Test
    void rejectsAnOutOfRangeLimitOrMissingCanvas() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> service.timeline(CANVAS_ID, 0)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> service.timeline(CANVAS_ID, 101)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> service.timeline(null, 10)).errorCode());
    }

    private static Task task(String prompt, Instant createdAt) {
        return new Task(Id.generate(), CANVAS_ID, 0, prompt, null, null, Map.of(), TaskStatus.SUCCEEDED,
                null, null, 1, createdAt);
    }

    private static MediaAsset asset(String mediaType, Instant createdAt) {
        return new MediaAsset(Id.generate(), null, CANVAS_ID, "file:///assets/a.png", mediaType, 10L,
                null, null, null, null, createdAt);
    }

    private static final class FakeTaskRepository implements TaskRepository {

        private final List<Task> tasks = new ArrayList<>();
        private PageRequest requestedPage;

        void add(Task task) {
            tasks.add(task);
        }

        @Override
        public Optional<Task> findById(Id taskId) {
            throw new AssertionError("findById must not be called");
        }

        @Override
        public List<Task> findActiveByCanvas(Id canvasId) {
            throw new AssertionError("findActiveByCanvas must not be called");
        }

        @Override
        public PageResponse<Task> search(TaskSearchCriteria criteria, PageRequest page) {
            requestedPage = page;
            List<Task> matches = tasks.stream()
                    .filter(task -> task.canvasId().equals(criteria.canvasId()))
                    .filter(task -> criteria.statuses().isEmpty() || criteria.statuses().contains(task.status()))
                    .sorted(Comparator.comparing(Task::createdAt).reversed())
                    .toList();
            List<Task> items = matches.stream().skip(page.offset()).limit(page.size()).toList();
            return PageResponse.of(items, matches.size(), page);
        }

        @Override
        public TaskStatusSummary summarize(Id canvasId) {
            throw new AssertionError("summarize must not be called");
        }

        @Override
        public void save(Task task) {
            throw new AssertionError("save must not be called");
        }
    }

    private static final class FakeAssetRepository implements AssetRepository {

        private final Map<Id, MediaAsset> assets = new LinkedHashMap<>();

        void add(MediaAsset asset) {
            assets.put(asset.assetId(), asset);
        }

        @Override
        public void save(MediaAsset asset) {
            throw new AssertionError("save must not be called");
        }

        @Override
        public Optional<MediaAsset> findById(Id assetId) {
            throw new AssertionError("findById must not be called");
        }

        @Override
        public List<MediaAsset> findByTask(Id taskId) {
            throw new AssertionError("findByTask must not be called");
        }

        @Override
        public List<MediaAsset> findByCanvas(Id canvasId) {
            return assets.values().stream()
                    .filter(asset -> canvasId.equals(asset.canvasId()))
                    .sorted(Comparator.comparing(MediaAsset::createdAt).reversed())
                    .toList();
        }

        @Override
        public void softDelete(Id assetId, Instant at) {
            throw new AssertionError("softDelete must not be called");
        }

        @Override
        public List<MediaAsset> findDeletedBefore(Instant cutoff, int limit) {
            throw new AssertionError("findDeletedBefore must not be called");
        }

        @Override
        public void purge(Id assetId) {
            throw new AssertionError("purge must not be called");
        }
    }
}
