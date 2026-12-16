package com.righthand.sandbox.infrastructure.tencent;

import java.util.List;
import tools.jackson.databind.JsonNode;

public record SandboxCodeResult(
        String stdout,
        boolean stdoutTruncated,
        String stderr,
        boolean stderrTruncated,
        List<JsonNode> results,
        JsonNode error,
        Integer executionCount) {
    public SandboxCodeResult {
        results = List.copyOf(results);
    }
}
