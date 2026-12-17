package com.righthand.sandbox.tencent;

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
