package com.righthand.sandbox.infrastructure.tencent;

import com.righthand.sandbox.config.SandboxSettings;
import com.righthand.sandbox.domain.SandboxDomainException;
import com.righthand.support.error.NotFoundException;
import com.tencentcloudapi.ags.v20250920.AgsClient;
import com.tencentcloudapi.ags.v20250920.models.AcquireSandboxInstanceTokenRequest;
import com.tencentcloudapi.ags.v20250920.models.AcquireSandboxInstanceTokenResponse;
import com.tencentcloudapi.ags.v20250920.models.DescribeSandboxInstancesRequest;
import com.tencentcloudapi.ags.v20250920.models.DescribeSandboxInstancesResponse;
import com.tencentcloudapi.ags.v20250920.models.PauseSandboxInstanceRequest;
import com.tencentcloudapi.ags.v20250920.models.ResumeSandboxInstanceRequest;
import com.tencentcloudapi.ags.v20250920.models.SandboxInstance;
import com.tencentcloudapi.ags.v20250920.models.StartSandboxInstanceRequest;
import com.tencentcloudapi.ags.v20250920.models.StartSandboxInstanceResponse;
import com.tencentcloudapi.ags.v20250920.models.StopSandboxInstanceRequest;
import com.tencentcloudapi.ags.v20250920.models.UpdateSandboxInstanceRequest;
import com.tencentcloudapi.common.Credential;
import com.tencentcloudapi.common.exception.TencentCloudSDKException;
import com.tencentcloudapi.common.profile.ClientProfile;
import com.tencentcloudapi.common.profile.HttpProfile;
import java.net.URI;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import org.springframework.util.StringUtils;

public final class TencentAgsSdkControlPlane implements TencentSandboxControlPlane {
    private static final String RUNNING = "RUNNING";
    private static final String STARTING = "STARTING";
    private static final long STARTUP_POLL_INTERVAL_MS = 500;

    private final SandboxSettings settings;
    private final TencentAgsCredentialProvider credentialProvider;
    private final Object clientLock = new Object();
    private volatile AgsClient client;
    private volatile TencentAgsCredentials clientCredentials;

    public TencentAgsSdkControlPlane(
            SandboxSettings settings, TencentAgsCredentialProvider credentialProvider) {
        this.settings = settings;
        this.credentialProvider = credentialProvider;
    }

    @Override
    public TencentSandboxInfo createSandbox(String template, int timeoutSeconds) {
        StartSandboxInstanceRequest request = new StartSandboxInstanceRequest();
        request.setToolName(template);
        request.setTimeout(timeoutValue(timeoutSeconds));
        StartSandboxInstanceResponse response = call(() -> client().StartSandboxInstance(request));
        SandboxInstance instance = response == null ? null : response.getInstance();
        if (instance == null || !StringUtils.hasText(instance.getInstanceId())) {
            throw new SandboxDomainException(
                    "SANDBOX_INVALID_RESPONSE", "The sandbox provider did not return an instance id.");
        }
        SandboxInstance running = awaitRunning(instance);
        AcquireSandboxInstanceTokenResponse token = acquireToken(running.getInstanceId());
        return new TencentSandboxInfo(
                running.getInstanceId(),
                running.getToolName(),
                null,
                token.getToken(),
                token.getTrafficToken(),
                settings.domain(),
                running.getStatus(),
                resolveExpiresAt(token.getExpiresAt(), running.getExpiresAt(), timeoutSeconds));
    }

    @Override
    public TencentSandboxInfo getSandbox(String sandboxId) {
        SandboxInstance instance = describe(sandboxId);
        Instant expiresAt = parseInstant(instance.getExpiresAt());
        if (expiresAt == null && instance.getTimeoutSeconds() != null && instance.getTimeoutSeconds() > 0) {
            expiresAt = Instant.now().plusSeconds(instance.getTimeoutSeconds());
        }
        return new TencentSandboxInfo(
                instance.getInstanceId(),
                instance.getToolName(),
                null,
                null,
                null,
                settings.domain(),
                instance.getStatus(),
                expiresAt);
    }

    @Override
    public boolean killSandbox(String sandboxId) {
        StopSandboxInstanceRequest request = new StopSandboxInstanceRequest();
        request.setInstanceId(sandboxId);
        try {
            call(() -> client().StopSandboxInstance(request));
            return true;
        } catch (NotFoundException exception) {
            return false;
        }
    }

    @Override
    public void pauseSandbox(String sandboxId) {
        PauseSandboxInstanceRequest request = new PauseSandboxInstanceRequest();
        request.setInstanceId(sandboxId);
        call(() -> client().PauseSandboxInstance(request));
    }

    @Override
    public Optional<TencentSandboxInfo> resumeSandbox(String sandboxId, int timeoutSeconds) {
        ResumeSandboxInstanceRequest request = new ResumeSandboxInstanceRequest();
        request.setInstanceId(sandboxId);
        request.setTimeout(timeoutValue(timeoutSeconds));
        call(() -> client().ResumeSandboxInstance(request));
        AcquireSandboxInstanceTokenResponse token = acquireToken(sandboxId);
        TencentSandboxInfo resumed = new TencentSandboxInfo(
                sandboxId,
                null,
                null,
                token.getToken(),
                token.getTrafficToken(),
                settings.domain(),
                RUNNING,
                resolveExpiresAt(token.getExpiresAt(), null, timeoutSeconds));
        return Optional.of(resumed);
    }

    @Override
    public void setTimeout(String sandboxId, int timeoutSeconds) {
        UpdateSandboxInstanceRequest request = new UpdateSandboxInstanceRequest();
        request.setInstanceId(sandboxId);
        request.setTimeout(timeoutValue(timeoutSeconds));
        call(() -> client().UpdateSandboxInstance(request));
    }

    private SandboxInstance awaitRunning(SandboxInstance instance) {
        if (!STARTING.equals(instance.getStatus())) {
            requireUsableState(instance);
            return instance;
        }
        long deadlineNanos = System.nanoTime() + settings.requestTimeoutMs() * 1_000_000L;
        SandboxInstance current = instance;
        while (STARTING.equals(current.getStatus()) && System.nanoTime() < deadlineNanos) {
            try {
                Thread.sleep(STARTUP_POLL_INTERVAL_MS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new SandboxDomainException(
                        "SANDBOX_UNAVAILABLE", "The sandbox provider request was interrupted.", exception);
            }
            current = describe(instance.getInstanceId());
        }
        if (STARTING.equals(current.getStatus())) {
            throw new SandboxDomainException(
                    "SANDBOX_TIMEOUT", "The sandbox instance did not become ready in time.");
        }
        requireUsableState(current);
        return current;
    }

    private static void requireUsableState(SandboxInstance instance) {
        String status = instance.getStatus();
        if (!StringUtils.hasText(status) || RUNNING.equals(status)) {
            return;
        }
        throw new SandboxDomainException(
                "SANDBOX_UPSTREAM_ERROR", "The sandbox instance is in the " + status + " state.");
    }

    private SandboxInstance describe(String sandboxId) {
        DescribeSandboxInstancesRequest request = new DescribeSandboxInstancesRequest();
        request.setInstanceIds(new String[] {sandboxId});
        DescribeSandboxInstancesResponse response = call(() -> client().DescribeSandboxInstances(request));
        if (response == null) {
            throw new SandboxDomainException(
                    "SANDBOX_INVALID_RESPONSE", "The sandbox provider did not return an instance description.");
        }
        SandboxInstance[] instances = response.getInstanceSet();
        if (instances != null) {
            for (SandboxInstance instance : instances) {
                if (instance != null && sandboxId.equals(instance.getInstanceId())) {
                    return instance;
                }
            }
        }
        throw new NotFoundException(
                "SANDBOX_REMOTE_NOT_FOUND", "The sandbox was not found by the provider.");
    }

    private AcquireSandboxInstanceTokenResponse acquireToken(String sandboxId) {
        AcquireSandboxInstanceTokenRequest request = new AcquireSandboxInstanceTokenRequest();
        request.setInstanceId(sandboxId);
        AcquireSandboxInstanceTokenResponse response =
                call(() -> client().AcquireSandboxInstanceToken(request));
        if (response == null || !StringUtils.hasText(response.getToken())) {
            throw new SandboxDomainException(
                    "SANDBOX_INVALID_RESPONSE", "The sandbox provider did not return an access token.");
        }
        return response;
    }

    private AgsClient client() {
        TencentAgsCredentials currentCredentials = credentialProvider.requireCredentials();
        AgsClient existing = client;
        if (existing != null && currentCredentials.equals(clientCredentials)) {
            return existing;
        }
        synchronized (clientLock) {
            if (client != null && currentCredentials.equals(clientCredentials)) {
                return client;
            }
            AgsClient created = createClient(currentCredentials);
            clientCredentials = currentCredentials;
            client = created;
            return created;
        }
    }

    private AgsClient createClient(TencentAgsCredentials currentCredentials) {
        Credential credential = StringUtils.hasText(currentCredentials.sessionToken())
                ? new Credential(
                        currentCredentials.secretId(),
                        currentCredentials.secretKey(),
                        currentCredentials.sessionToken())
                : new Credential(currentCredentials.secretId(), currentCredentials.secretKey());
        ClientProfile profile = new ClientProfile();
        HttpProfile httpProfile = profile.getHttpProfile();
        int timeoutSeconds = timeoutSeconds(settings.requestTimeoutMs());
        httpProfile.setConnTimeout(timeoutSeconds);
        httpProfile.setReadTimeout(timeoutSeconds);
        httpProfile.setWriteTimeout(timeoutSeconds);
        if (settings.sdkEndpoint() != null) {
            URI endpoint = URI.create(settings.sdkEndpoint());
            httpProfile.setProtocol(endpoint.getScheme() + "://");
            httpProfile.setEndpoint(endpoint.getRawAuthority());
        }
        return new AgsClient(credential, settings.region(), profile);
    }

    private static int timeoutSeconds(long requestTimeoutMs) {
        long seconds = Math.max(1L, (requestTimeoutMs + 999L) / 1000L);
        return seconds > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) seconds;
    }

    private static String timeoutValue(int timeoutSeconds) {
        return timeoutSeconds + "s";
    }

    private static Instant resolveExpiresAt(String tokenExpiresAt, String instanceExpiresAt, int timeoutSeconds) {
        Instant expiresAt = parseInstant(tokenExpiresAt);
        if (expiresAt == null) {
            expiresAt = parseInstant(instanceExpiresAt);
        }
        return expiresAt != null ? expiresAt : Instant.now().plusSeconds(timeoutSeconds);
    }

    private static Instant parseInstant(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return OffsetDateTime.parse(value).toInstant();
        } catch (DateTimeParseException ignored) {
            try {
                return Instant.parse(value);
            } catch (DateTimeParseException ignoredAgain) {
                return null;
            }
        }
    }

    private <T> T call(SdkCall<T> call) {
        try {
            return call.invoke();
        } catch (TencentCloudSDKException exception) {
            throw TencentAgsErrorTranslator.translate(exception);
        }
    }

    @FunctionalInterface
    private interface SdkCall<T> {
        T invoke() throws TencentCloudSDKException;
    }
}
