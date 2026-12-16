package com.righthand.sandbox.infrastructure.tencent;

import java.time.Instant;

public record TencentSandboxInfo(
        String sandboxId,
        String templateId,
        String envdVersion,
        String envdAccessToken,
        String trafficAccessToken,
        String domain,
        String state,
        Instant expiresAt) {
}
