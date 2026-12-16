package com.righthand.sandbox.infrastructure.tencent;

import java.util.Optional;

public interface TencentSandboxControlPlane {
    TencentSandboxInfo createSandbox(String template, int timeoutSeconds);

    TencentSandboxInfo getSandbox(String sandboxId);

    boolean killSandbox(String sandboxId);

    void pauseSandbox(String sandboxId);

    Optional<TencentSandboxInfo> resumeSandbox(String sandboxId, int timeoutSeconds);

    void setTimeout(String sandboxId, int timeoutSeconds);
}
