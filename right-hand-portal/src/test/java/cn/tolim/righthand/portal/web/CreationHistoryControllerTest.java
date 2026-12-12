package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.domain.task.TaskSearchCriteria;
import cn.tolim.righthand.domain.task.TaskStatusSummary;
import cn.tolim.righthand.task.history.CreationHistoryService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

class CreationHistoryControllerTest {

    private static final Id CANVAS_ID = Id.of("33333333-3333-3333-3333-333333333333");

    private final RecordingTaskRepository tasks = new RecordingTaskRepository();
    private final RecordingAssetRepository assets = new RecordingAssetRepository();
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new CreationHistoryController(new CreationHistoryService(tasks, assets)))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void creationHistoryReturnsTasksAndAssetsNewestFirst() throws Exception {
        Task task = new Task(Id.of("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"), CANVAS_ID, 2, "a poster",
                "openai", "gpt-image-1", Map.of(), TaskStatus.SUCCEEDED, null, null, 1,
                Instant.parse("2026-12-11T10:00:00Z"));
        MediaAsset asset = new MediaAsset(Id.of("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"), task.taskId(),
                CANVAS_ID, "file:///assets/a.png", "image/png", 42L, 512, 512, null, null,
                Instant.parse("2026-12-11T11:00:00Z"));
        tasks.add(task);
        assets.add(asset);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/creation-history", CANVAS_ID.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries.length()").value(2))
                .andExpect(jsonPath("$.entries[0].type").value("asset"))
                .andExpect(jsonPath("$.entries[0].at").value("2026-12-11T11:00:00Z"))
                .andExpect(jsonPath("$.entries[0].refId").value(asset.assetId().value()))
                .andExpect(jsonPath("$.entries[0].summary").value("image/png"))
                .andExpect(jsonPath("$.entries[1].type").value("task"))
                .andExpect(jsonPath("$.entries[1].refId").value(task.taskId().value()))
                .andExpect(jsonPath("$.entries[1].summary").value("a poster"));

        assertEquals(new PageRequest(0, 50, List.of()), tasks.requestedPage);
    }

    @Test
    void creationHistoryAppliesTheRequestedLimit() throws Exception {
        for (int index = 0; index < 5; index++) {
            tasks.add(new Task(Id.generate(), CANVAS_ID, 0, "prompt-" + index, null, null, Map.of(),
                    TaskStatus.SUCCEEDED, null, null, 1,
                    Instant.parse("2026-12-11T10:00:00Z").plusSeconds(index)));
        }

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/creation-history", CANVAS_ID.value())
                        .param("limit", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries.length()").value(2))
                .andExpect(jsonPath("$.entries[0].summary").value("prompt-4"));

        assertEquals(2, tasks.requestedPage.size());
    }

    @Test
    void creationHistoryReturnsAnEmptyTimelineWithoutEntries() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/creation-history", CANVAS_ID.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries.length()").value(0));
    }

    @Test
    void creationHistoryRejectsAnUnparseableOrOutOfRangeLimit() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/creation-history", CANVAS_ID.value())
                        .param("limit", "many"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/creation-history", CANVAS_ID.value())
                        .param("limit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/creation-history", CANVAS_ID.value())
                        .param("limit", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void creationHistoryRejectsAnInvalidCanvasId() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/creation-history", "not-an-id"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    private static final class RecordingTaskRepository implements TaskRepository {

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

    private static final class RecordingAssetRepository implements AssetRepository {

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
