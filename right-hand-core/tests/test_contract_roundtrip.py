"""Roundtrip checks for the committed agent API contract models."""

import uuid
from datetime import UTC, datetime

from contracts.agent_api import CheckpointArtifact, RunResponse, TaskCheckpoint, TaskStatus


def test_run_response_roundtrip_keeps_checkpoint() -> None:
    checkpoint = TaskCheckpoint(
        providerTaskIds=["provider-1"],
        artifacts=[CheckpointArtifact(uri="s3://bucket/artifact.png", sha256="a" * 64)],
        resumeToken="resume-1",
        updatedAt=datetime(2026, 1, 1, tzinfo=UTC),
    )
    response = RunResponse(
        taskId=uuid.UUID("00000000-0000-0000-0000-000000000001"),
        status=TaskStatus.SUCCEEDED,
        operations=[],
        replayed=True,
        checkpoint=checkpoint,
    )

    roundtrip = RunResponse.model_validate_json(response.model_dump_json())

    assert roundtrip == response
    assert roundtrip.checkpoint is not None
    assert roundtrip.checkpoint.resumeToken == "resume-1"
