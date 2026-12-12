package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.sync.CanvasSyncStatusService;
import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.CanvasEditLeaseRepository;
import cn.tolim.righthand.domain.canvas.LeaseRecord;
import cn.tolim.righthand.domain.task.Task;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;

class CanvasSyncStatusControllerTest {

    private static final Id CANVAS_ID = Id.of("22222222-2222-2222-2222-222222222222");
    private static final Id FIRST_NODE_ID = Id.of("11111111-1111-1111-1111-111111111111");
    private static final Id SECOND_NODE_ID = Id.of("22222222-2222-2222-2222-222222222223");
    private static final Instant EXPIRES_AT = Instant.parse("2099-01-01T00:00:00Z");

    private final LeaseFixture leases = new LeaseFixture();
    private final InMemoryTaskRepository tasks = new InMemoryTaskRepository();
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new CanvasSyncStatusController(
                    new CanvasSyncStatusService(leases, tasks)))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void statusReportsActiveLeasesAndActiveTasks() throws Exception {
        leases.put(new LeaseRecord(CANVAS_ID, SECOND_NODE_ID, "bob", "token-b", EXPIRES_AT));
        leases.put(new LeaseRecord(CANVAS_ID, FIRST_NODE_ID, "alice", "token-a", EXPIRES_AT));
        tasks.save(task(TaskStatus.RUNNING));
        tasks.save(task(TaskStatus.SUCCEEDED));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/sync-status", CANVAS_ID.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leases.length()").value(2))
                .andExpect(jsonPath("$.leases[0].nodeId").value(FIRST_NODE_ID.value()))
                .andExpect(jsonPath("$.leases[0].holder").value("alice"))
                .andExpect(jsonPath("$.leases[0].expiresAt").value(EXPIRES_AT.toString()))
                .andExpect(jsonPath("$.leases[1].nodeId").value(SECOND_NODE_ID.value()))
                .andExpect(jsonPath("$.activeTasks").value(1));
    }

    @Test
    void statusIsEmptyForAnIdleCanvas() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/sync-status", CANVAS_ID.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leases.length()").value(0))
                .andExpect(jsonPath("$.activeTasks").value(0));
    }

    @Test
    void statusRejectsAnUnparseableCanvasId() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/sync-status", "not-a-uuid"))
                .andExpect(status().isBadRequest());
    }

    private Task task(TaskStatus status) {
        return new Task(Id.generate(), CANVAS_ID, 1, "draw", "openai", "gpt-image-1", Map.of(), status,
                null, null, 0, Instant.parse("2026-12-12T00:00:00Z"));
    }

    private static final class LeaseFixture implements CanvasEditLeaseRepository {

        private final Map<String, LeaseRecord> records = new LinkedHashMap<>();

        private static String key(Id canvasId, Id nodeId) {
            return canvasId.value() + "/" + nodeId.value();
        }

        void put(LeaseRecord record) {
            records.put(key(record.canvasId(), record.nodeId()), record);
        }

        @Override
        public Optional<LeaseRecord> find(Id canvasId, Id nodeId) {
            return Optional.ofNullable(records.get(key(canvasId, nodeId)));
        }

        @Override
        public Optional<LeaseRecord> findByToken(String token) {
            return records.values().stream().filter(record -> token.equals(record.token())).findFirst();
        }

        @Override
        public List<LeaseRecord> findByCanvas(Id canvasId) {
            return new ArrayList<>(records.values()).stream()
                    .filter(record -> record.canvasId().equals(canvasId))
                    .toList();
        }

        @Override
        public void save(LeaseRecord record) {
            records.put(key(record.canvasId(), record.nodeId()), record);
        }

        @Override
        public void delete(Id canvasId, Id nodeId) {
            records.remove(key(canvasId, nodeId));
        }
    }
}
