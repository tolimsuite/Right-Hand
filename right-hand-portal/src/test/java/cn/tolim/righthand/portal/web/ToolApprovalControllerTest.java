package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.agent.AgentErrorCode;
import cn.tolim.righthand.agent.HttpToolApprovalGateway;
import cn.tolim.righthand.agent.ToolApprovalCodes;
import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.web.MutationId;
import cn.tolim.righthand.domain.canvas.ApplyResult;
import cn.tolim.righthand.domain.canvas.CanvasOperationApplier;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.canvas.OperationTarget;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.AgentDeltaChannel;
import cn.tolim.righthand.domain.task.AgentDeltaListener;
import cn.tolim.righthand.domain.task.AgentGateway;
import cn.tolim.righthand.domain.task.AgentRunResult;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskCheckpoint;
import cn.tolim.righthand.domain.task.TaskFailure;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ToolApprovalControllerTest {

    private static final String BASE_URL = "http://agent.test";
    private static final String DECISIONS = "/apis/right-hand.tolim.cn/v1/approvals/tool-calls";
    private static final String TOKEN = "approval-token-1";
    private static final Instant CREATED_AT = Instant.parse("2026-12-12T00:00:00Z");

    private final InMemoryTaskRepository tasks = new InMemoryTaskRepository();
    private final RecordingAgentGateway agentGateway = new RecordingAgentGateway();
    private final RecordingApplier applier = new RecordingApplier();
    private final RecordingPublisher publisher = new RecordingPublisher();
    private MockRestServiceServer server;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        mockMvc = MockMvcBuilders
                .standaloneSetup(new ToolApprovalController(tasks, agentGateway, applier, publisher,
                        new HttpToolApprovalGateway(builder.build(), BASE_URL, "internal-secret")))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(new RequestContextFilter())
                .build();
    }

    @Test
    void approveResumesTheWaitingTaskAndAppliesTheReturnedOperations() throws Exception {
        Task task = waitingTask();
        server.expect(requestTo(decisionUrl(task, "approve")))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(view(task, "APPROVED"), MediaType.APPLICATION_JSON));
        Operation operation = operation(task.taskId());
        agentGateway.result = AgentRunResult.succeeded(List.of(operation),
                new TaskCheckpoint(List.of(), List.of(), "resume-2", CREATED_AT.plusSeconds(5)), false);

        mockMvc.perform(post(DECISIONS + "/{taskId}/{token}/approve", task.taskId().value(), TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.token").value(TOKEN));

        Task resumed = tasks.findById(task.taskId()).orElseThrow();
        assertEquals(TaskStatus.SUCCEEDED, resumed.status());
        assertEquals("resume-2", resumed.checkpoint().resumeToken());
        assertEquals(List.of(task.checkpoint()), agentGateway.resumeFrom);
        assertEquals(List.of(List.of(operation)), applier.batches);
        assertEquals(List.of(TaskStatus.RUNNING, TaskStatus.SUCCEEDED), publisher.statuses);
        assertEquals(List.of(List.of(operation)), publisher.results);
        server.verify();
    }

    @Test
    void rejectResumesTheRunAndReparksOnTheNextPendingApproval() throws Exception {
        Task task = waitingTask();
        server.expect(requestTo(decisionUrl(task, "reject")))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(view(task, "REJECTED"), MediaType.APPLICATION_JSON));
        TaskCheckpoint next = new TaskCheckpoint(List.of(), List.of(), "resume-2", CREATED_AT.plusSeconds(5));
        agentGateway.result = AgentRunResult.failed(new TaskFailure(ToolApprovalCodes.APPROVAL_REQUIRED,
                "tool_approval_required: probe token-2"), next);

        mockMvc.perform(post(DECISIONS + "/{taskId}/{token}/reject", task.taskId().value(), TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        Task resumed = tasks.findById(task.taskId()).orElseThrow();
        assertEquals(TaskStatus.FAILED, resumed.status());
        assertEquals(ToolApprovalCodes.APPROVAL_REQUIRED, resumed.failure().code());
        assertEquals("resume-2", resumed.checkpoint().resumeToken());
        assertEquals(List.of(TaskStatus.RUNNING, TaskStatus.FAILED), publisher.statuses);
        assertEquals(List.of(ToolApprovalCodes.APPROVAL_REQUIRED), publisher.errors);
        server.verify();
    }

    @Test
    void approvalReturnsNotFoundWhenTheAgentDoesNotKnowTheToken() throws Exception {
        Task task = waitingTask();
        server.expect(requestTo(decisionUrl(task, "approve")))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        mockMvc.perform(post(DECISIONS + "/{taskId}/{token}/approve", task.taskId().value(), TOKEN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("AGENT_5006"));

        assertEquals(TaskStatus.FAILED, tasks.findById(task.taskId()).orElseThrow().status());
        assertTrue(agentGateway.resumeFrom.isEmpty());
        server.verify();
    }

    @Test
    void approvalReturnsConflictWhenTheDecisionWasAlreadyMade() throws Exception {
        Task task = waitingTask();
        server.expect(requestTo(decisionUrl(task, "approve")))
                .andRespond(withStatus(HttpStatus.CONFLICT));

        mockMvc.perform(post(DECISIONS + "/{taskId}/{token}/approve", task.taskId().value(), TOKEN))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("AGENT_5007"));

        assertTrue(agentGateway.resumeFrom.isEmpty());
        server.verify();
    }

    @Test
    void approvalOfAnUnknownTaskReturnsNotFoundWithoutCallingTheAgent() throws Exception {
        mockMvc.perform(post(DECISIONS + "/{taskId}/{token}/approve", Id.generate().value(), TOKEN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TASK_3000"));

        server.verify();
    }

    @Test
    void approvalWhileTheTaskIsNotWaitingDoesNotResumeIt() throws Exception {
        Task task = new Task(Id.generate(), Id.generate(), 1, "draw a cat", null, null, Map.of(),
                TaskStatus.SUCCEEDED, null, null, 1, CREATED_AT);
        tasks.save(task);
        server.expect(requestTo(decisionUrl(task, "approve")))
                .andRespond(withSuccess(view(task, "APPROVED"), MediaType.APPLICATION_JSON));

        mockMvc.perform(post(DECISIONS + "/{taskId}/{token}/approve", task.taskId().value(), TOKEN))
                .andExpect(status().isOk());

        assertEquals(TaskStatus.SUCCEEDED, tasks.findById(task.taskId()).orElseThrow().status());
        assertTrue(agentGateway.resumeFrom.isEmpty());
        server.verify();
    }

    @Test
    void aFailedResumeMarksTheTaskFailedWithTheResumeCode() throws Exception {
        Task task = waitingTask();
        server.expect(requestTo(decisionUrl(task, "approve")))
                .andRespond(withSuccess(view(task, "APPROVED"), MediaType.APPLICATION_JSON));
        agentGateway.failure = new BizException(AgentErrorCode.REQUEST_FAILED, 503);

        mockMvc.perform(post(DECISIONS + "/{taskId}/{token}/approve", task.taskId().value(), TOKEN))
                .andExpect(status().isOk());

        Task resumed = tasks.findById(task.taskId()).orElseThrow();
        assertEquals(TaskStatus.FAILED, resumed.status());
        assertEquals("TOOL_APPROVAL_RESUME_FAILED", resumed.failure().code());
        assertEquals(List.of("TOOL_APPROVAL_RESUME_FAILED"), publisher.errors);
        server.verify();
    }

    @Test
    void anUnsafeApprovalTokenIsRejectedBeforeForwarding() throws Exception {
        Task task = waitingTask();

        mockMvc.perform(post(DECISIONS + "/{taskId}/{token}/approve", task.taskId().value(), "bad.token!"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        server.verify();
    }

    @Test
    void decisionPathsStayUnderTheApprovalAdminPrefix() {
        RequestMapping mapping = ToolApprovalController.class.getAnnotation(RequestMapping.class);

        assertTrue(mapping.value()[0].startsWith("/apis/right-hand.tolim.cn/v1/approvals/"), mapping.value()[0]);
    }

    private Task waitingTask() {
        TaskCheckpoint checkpoint = new TaskCheckpoint(List.of(), List.of(), "resume-approval", CREATED_AT);
        Task task = new Task(Id.generate(), Id.generate(), 1, "draw a cat", null, null, Map.of(),
                TaskStatus.FAILED, new TaskFailure(ToolApprovalCodes.APPROVAL_REQUIRED,
                        "tool_approval_required: probe " + TOKEN), checkpoint, 2, CREATED_AT);
        tasks.save(task);
        return task;
    }

    private static String decisionUrl(Task task, String decision) {
        return BASE_URL + "/apis/right-hand.tolim.cn/v1/runs/" + task.taskId().value()
                + "/tool-approvals/" + TOKEN + "/" + decision;
    }

    private static Operation operation(Id taskId) {
        return new Operation(Id.generate(), taskId, "element.add", new OperationTarget(Id.generate(), null),
                Map.of("shape", "rect"), null, MutationId.of("task-1-op-1"), 3);
    }

    private static String view(Task task, String status) {
        return """
                {
                  "taskId": "%s",
                  "token": "%s",
                  "tool": "probe",
                  "argumentsDigest": "%s",
                  "status": "%s",
                  "createdAt": "2026-12-12T00:00:00Z",
                  "decidedAt": "2026-12-12T00:01:00Z"
                }
                """.formatted(task.taskId().value(), TOKEN, "d".repeat(64), status);
    }

    private static final class RecordingAgentGateway implements AgentGateway {

        private final List<TaskCheckpoint> resumeFrom = new ArrayList<>();
        private AgentRunResult result = AgentRunResult.succeeded(List.of(), null, false);
        private BizException failure;

        @Override
        public AgentRunResult run(Task task, TaskCheckpoint checkpoint) {
            throw new AssertionError("run must not be called");
        }

        @Override
        public AgentRunResult runStreaming(Task task, TaskCheckpoint checkpoint, AgentDeltaListener listener) {
            resumeFrom.add(checkpoint);
            if (failure != null) {
                throw failure;
            }
            return result;
        }

        @Override
        public void cancel(Id taskId) {
            throw new AssertionError("cancel must not be called");
        }
    }

    private static final class RecordingApplier implements CanvasOperationApplier {

        private final List<List<Operation>> batches = new ArrayList<>();

        @Override
        public ApplyResult apply(List<Operation> operations) {
            batches.add(operations);
            return new ApplyResult(false, List.of());
        }
    }

    private static final class RecordingPublisher implements TaskProgressPublisher {

        private final List<TaskStatus> statuses = new ArrayList<>();
        private final List<List<Operation>> results = new ArrayList<>();
        private final List<String> errors = new ArrayList<>();

        @Override
        public void status(Id taskId, TaskStatus status) {
            statuses.add(status);
        }

        @Override
        public void progress(Id taskId, double percent, String message) {
            throw new AssertionError("progress must not be called");
        }

        @Override
        public void delta(Id taskId, AgentDeltaChannel channel, String delta) {
            throw new AssertionError("delta must not be called");
        }

        @Override
        public void result(Id taskId, List<Operation> operations) {
            results.add(operations);
        }

        @Override
        public void error(Id taskId, String code, String message) {
            errors.add(code);
        }
    }
}
