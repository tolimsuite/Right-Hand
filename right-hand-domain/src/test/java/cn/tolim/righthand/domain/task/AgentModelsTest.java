package cn.tolim.righthand.domain.task;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Operation;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgentModelsTest {

    private static final String SHA = "a".repeat(64);
    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");

    @Test
    void buildsCheckpointArtifacts() {
        CheckpointArtifact artifact = new CheckpointArtifact("file:///a.mp4", SHA, 10L);
        assertEquals(artifact, new CheckpointArtifact("file:///a.mp4", SHA, 10L));
        assertEquals(artifact.hashCode(), new CheckpointArtifact("file:///a.mp4", SHA, 10L).hashCode());
        assertFalse(artifact.toString().isBlank());
        assertThrows(BizException.class, () -> new CheckpointArtifact(" ", SHA, 10L));
        assertThrows(BizException.class, () -> new CheckpointArtifact("file:///a", "short", 10L));
        assertThrows(BizException.class, () -> new CheckpointArtifact("file:///a", SHA, -1L));
    }

    @Test
    void buildsTaskCheckpoints() {
        TaskCheckpoint checkpoint = new TaskCheckpoint(List.of("p-1"),
                List.of(new CheckpointArtifact("file:///a.mp4", SHA, null)), "resume-1", NOW);
        assertEquals(checkpoint, new TaskCheckpoint(List.of("p-1"),
                List.of(new CheckpointArtifact("file:///a.mp4", SHA, null)), "resume-1", NOW));
        assertEquals(checkpoint.hashCode(), new TaskCheckpoint(List.of("p-1"),
                List.of(new CheckpointArtifact("file:///a.mp4", SHA, null)), "resume-1", NOW).hashCode());
        assertFalse(checkpoint.toString().isBlank());
        assertThrows(BizException.class, () -> new TaskCheckpoint(null, List.of(), null, NOW));
        assertThrows(BizException.class, () -> new TaskCheckpoint(List.of(), List.of(), null, null));
    }

    @Test
    void enforcesRunResultInvariants() {
        TaskFailure failure = new TaskFailure("AGENT_FAILED", "boom");
        AgentRunResult failed = AgentRunResult.failed(failure, null);
        assertFalse(failed.succeeded());
        assertEquals(failure, failed.failure());

        AgentRunResult succeeded = AgentRunResult.succeeded(List.of(), null, true);
        assertTrue(succeeded.succeeded());
        assertTrue(succeeded.replayed());
        assertEquals(List.of(), succeeded.operations());

        assertThrows(BizException.class, () -> new AgentRunResult(true, List.of(), failure, null, false));
        assertThrows(BizException.class,
                () -> new AgentRunResult(false, List.of(), null, null, false));
        Operation op = new Operation(Id.generate(), Id.generate(), "element.add",
                new cn.tolim.righthand.domain.canvas.OperationTarget(Id.generate(), null),
                java.util.Map.of(), null, cn.tolim.righthand.communal.web.MutationId.of("task-1-op-1"), 1);
        assertEquals(List.of(op), AgentRunResult.succeeded(List.of(op), null, false).operations());
    }
}
