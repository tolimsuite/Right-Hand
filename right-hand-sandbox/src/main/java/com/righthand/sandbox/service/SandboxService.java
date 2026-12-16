package com.righthand.sandbox.service;

import com.righthand.communal.page.PageResult;
import com.righthand.sandbox.config.SandboxAuthMode;
import com.righthand.sandbox.config.SandboxSettings;
import com.righthand.sandbox.domain.SandboxDomainException;
import com.righthand.sandbox.domain.SandboxExecutionMode;
import com.righthand.sandbox.domain.SandboxExecutionStatus;
import com.righthand.sandbox.domain.SandboxProvider;
import com.righthand.sandbox.domain.SandboxSessionState;
import com.righthand.sandbox.infrastructure.persistence.SandboxExecutionEntity;
import com.righthand.sandbox.infrastructure.persistence.SandboxExecutionRepository;
import com.righthand.sandbox.infrastructure.persistence.SandboxSessionEntity;
import com.righthand.sandbox.infrastructure.persistence.SandboxSessionRepository;
import com.righthand.sandbox.infrastructure.tencent.SandboxApiKeyProvider;
import com.righthand.sandbox.infrastructure.tencent.SandboxCodeResult;
import com.righthand.sandbox.infrastructure.tencent.TencentAgsCredentialProvider;
import com.righthand.sandbox.infrastructure.tencent.TencentSandboxClient;
import com.righthand.sandbox.infrastructure.tencent.TencentSandboxInfo;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.DomainException;
import com.righthand.support.error.ForbiddenException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import jakarta.persistence.criteria.Predicate;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

@Service
public class SandboxService {
    private static final Logger LOG = LoggerFactory.getLogger(SandboxService.class);
    private static final Set<SandboxSessionState> EXPIRABLE_STATES =
            EnumSet.of(SandboxSessionState.ACTIVE, SandboxSessionState.PAUSED);
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_TEMPLATE_LENGTH = 200;
    private static final int MAX_LANGUAGE_LENGTH = 64;
    private static final int MAX_PATH_LENGTH = 1024;
    private static final int MAX_ERROR_MESSAGE_LENGTH = 500;
    private static final int ASSISTANT_RUN_LOCK_STRIPES = 64;

    private final SandboxSettings settings;
    private final SandboxSessionRepository sessionRepository;
    private final SandboxExecutionRepository executionRepository;
    private final TencentSandboxClient client;
    private final SandboxApiKeyProvider apiKeyProvider;
    private final TencentAgsCredentialProvider agsCredentialProvider;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final Object[] assistantRunCreationLocks;

    public SandboxService(
            SandboxSettings settings,
            SandboxSessionRepository sessionRepository,
            SandboxExecutionRepository executionRepository,
            TencentSandboxClient client,
            SandboxApiKeyProvider apiKeyProvider,
            TencentAgsCredentialProvider agsCredentialProvider,
            ObjectMapper objectMapper,
            Clock clock) {
        this.settings = settings;
        this.sessionRepository = sessionRepository;
        this.executionRepository = executionRepository;
        this.client = client;
        this.apiKeyProvider = apiKeyProvider;
        this.agsCredentialProvider = agsCredentialProvider;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.assistantRunCreationLocks = new Object[ASSISTANT_RUN_LOCK_STRIPES];
        for (int index = 0; index < assistantRunCreationLocks.length; index++) {
            assistantRunCreationLocks[index] = new Object();
        }
    }

    public SandboxSessionView createSession(
            long ownerUserId, Long runtimeRunId, String templateOverride, Integer timeoutSecondsOverride) {
        requireEnabled();
        if (ownerUserId <= 0) {
            throw new ValidationException("INVALID_SANDBOX_OWNER", "Owner user id must be positive.");
        }
        if (runtimeRunId != null && runtimeRunId <= 0) {
            throw new ValidationException("INVALID_SANDBOX_RUNTIME_RUN", "runtimeRunId must be positive.");
        }
        return createSession(ownerUserId, runtimeRunId, null, templateOverride, timeoutSecondsOverride);
    }

    public SandboxSessionView createAssistantSession(
            long ownerUserId, long assistantRunId, String templateOverride, Integer timeoutSecondsOverride) {
        requireEnabled();
        if (ownerUserId <= 0) {
            throw new ValidationException("INVALID_SANDBOX_OWNER", "Owner user id must be positive.");
        }
        requireAssistantRunId(assistantRunId);
        return createSession(ownerUserId, null, assistantRunId, templateOverride, timeoutSecondsOverride);
    }

    private SandboxSessionView createSession(
            long ownerUserId,
            Long runtimeRunId,
            Long assistantRunId,
            String templateOverride,
            Integer timeoutSecondsOverride) {
        String template = normalizeTemplate(templateOverride);
        int timeoutSeconds = timeoutSecondsOverride == null
                ? settings.defaultTimeoutSeconds()
                : timeoutSecondsOverride;
        validateTimeout(timeoutSeconds);
        requireProviderCredentials();
        Instant now = clock.instant();
        SandboxSessionEntity session = sessionRepository.save(new SandboxSessionEntity(
                ownerUserId,
                runtimeRunId,
                assistantRunId,
                SandboxProvider.TENCENT_AGS,
                template,
                now,
                now.plusSeconds(timeoutSeconds)));
        try {
            TencentSandboxInfo created = client.createSandbox(template, timeoutSeconds);
            Instant activeAt = clock.instant();
            session.markActive(
                    created.sandboxId(),
                    created.envdAccessToken(),
                    created.trafficAccessToken(),
                    created.domain(),
                    activeAt.plusSeconds(timeoutSeconds),
                    activeAt);
            return toSessionView(sessionRepository.save(session));
        } catch (RuntimeException exception) {
            String code = exception instanceof DomainException domain
                    ? domain.code()
                    : "SANDBOX_CREATION_FAILED";
            String message = exception instanceof DomainException
                    ? exception.getMessage()
                    : "Sandbox creation failed.";
            session.markFailed(code, truncate(message, MAX_ERROR_MESSAGE_LENGTH), clock.instant());
            sessionRepository.save(session);
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public SandboxSessionView getSessionForOwner(long sessionId, long ownerUserId, boolean admin) {
        requireEnabled();
        return toSessionView(requireAccessibleSession(sessionId, ownerUserId, admin));
    }

    @Transactional(readOnly = true)
    public PageResult<SandboxSessionView> listSessions(
            long ownerUserId, boolean admin, String statusFilter, int page, int size) {
        requireEnabled();
        validatePage(page, size);
        SandboxSessionState state = parseStateFilter(statusFilter);
        Specification<SandboxSessionEntity> specification = (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (!admin) {
                predicates.add(builder.equal(root.get("ownerUserId"), ownerUserId));
            }
            if (state != null) {
                predicates.add(builder.equal(root.get("state"), state));
            }
            return predicates.isEmpty()
                    ? builder.conjunction()
                    : builder.and(predicates.toArray(Predicate[]::new));
        };
        Page<SandboxSessionEntity> result = sessionRepository.findAll(
                specification,
                PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
        return new PageResult<>(
                result.getContent().stream().map(SandboxService::toSessionView).toList(),
                page,
                size,
                result.getTotalElements());
    }

    public SandboxSessionView pauseSession(long sessionId, long ownerUserId, boolean admin) {
        requireEnabled();
        SandboxSessionEntity session = requireAccessibleSession(sessionId, ownerUserId, admin);
        if (session.getState() == SandboxSessionState.PAUSED) {
            return toSessionView(session);
        }
        if (session.getState() != SandboxSessionState.ACTIVE) {
            throw new ConflictException(
                    "SANDBOX_SESSION_STATE_CONFLICT", "Only an active sandbox session can be paused.");
        }
        requireProviderCredentials();
        client.pauseSandbox(requireSandboxId(session));
        Instant now = clock.instant();
        session.markPaused(now);
        return toSessionView(sessionRepository.save(session));
    }

    public SandboxSessionView resumeSession(long sessionId, long ownerUserId, boolean admin) {
        requireEnabled();
        SandboxSessionEntity session = requireAccessibleSession(sessionId, ownerUserId, admin);
        if (session.getState() == SandboxSessionState.ACTIVE) {
            return toSessionView(session);
        }
        if (session.getState() != SandboxSessionState.PAUSED) {
            throw new ConflictException(
                    "SANDBOX_SESSION_STATE_CONFLICT", "Only a paused sandbox session can be resumed.");
        }
        requireProviderCredentials();
        int timeoutSeconds = settings.defaultTimeoutSeconds();
        Optional<TencentSandboxInfo> resumed = client.resumeSandbox(requireSandboxId(session), timeoutSeconds);
        Instant now = clock.instant();
        Instant expiresAt = resumed.map(TencentSandboxInfo::expiresAt).orElse(null);
        if (expiresAt == null) {
            expiresAt = now.plusSeconds(timeoutSeconds);
        }
        if (resumed.isPresent()) {
            TencentSandboxInfo info = resumed.get();
            session.markResumed(
                    info.envdAccessToken(), info.trafficAccessToken(), info.domain(), expiresAt, now);
        } else {
            session.markResumed(null, null, null, expiresAt, now);
        }
        return toSessionView(sessionRepository.save(session));
    }

    public SandboxSessionView updateTimeout(
            long sessionId, long ownerUserId, boolean admin, int timeoutSeconds) {
        requireEnabled();
        SandboxSessionEntity session = requireAccessibleSession(sessionId, ownerUserId, admin);
        validateTimeout(timeoutSeconds);
        if (session.getState() != SandboxSessionState.ACTIVE) {
            throw new ConflictException(
                    "SANDBOX_SESSION_STATE_CONFLICT",
                    "Only an active sandbox session can change its timeout.");
        }
        requireProviderCredentials();
        client.setTimeout(requireSandboxId(session), timeoutSeconds);
        Instant now = clock.instant();
        session.applyTimeout(now.plusSeconds(timeoutSeconds), now);
        return toSessionView(sessionRepository.save(session));
    }

    public SandboxSessionView terminateSession(long sessionId, long ownerUserId, boolean admin) {
        requireEnabled();
        SandboxSessionEntity session = requireAccessibleSession(sessionId, ownerUserId, admin);
        if (session.getState() == SandboxSessionState.STOPPED) {
            return toSessionView(session);
        }
        if (session.getSandboxId() != null) {
            requireProviderCredentials();
            client.killSandbox(session.getSandboxId());
        }
        Instant now = clock.instant();
        session.markStopped(now);
        return toSessionView(sessionRepository.save(session));
    }

    @Transactional(readOnly = true)
    public List<SandboxSessionView> findByRuntimeRunId(long runtimeRunId) {
        requireEnabled();
        return sessionRepository.findByRuntimeRunIdOrderByCreatedAtDescIdDesc(runtimeRunId).stream()
                .map(SandboxService::toSessionView)
                .toList();
    }

    public SandboxSessionView findOrCreateAssistantSession(long ownerUserId, long assistantRunId) {
        requireEnabled();
        requireAssistantRunId(assistantRunId);
        Optional<SandboxSessionEntity> existing = findActiveAssistantSession(ownerUserId, assistantRunId);
        if (existing.isPresent()) {
            return toSessionView(existing.get());
        }
        Object lock = assistantRunCreationLocks[
                (int) Math.floorMod(assistantRunId, (long) assistantRunCreationLocks.length)];
        synchronized (lock) {
            existing = findActiveAssistantSession(ownerUserId, assistantRunId);
            if (existing.isPresent()) {
                return toSessionView(existing.get());
            }
            return createAssistantSession(ownerUserId, assistantRunId, null, null);
        }
    }

    @Transactional(readOnly = true)
    public List<SandboxSessionView> findByAssistantRunId(long assistantRunId) {
        requireEnabled();
        return sessionRepository.findByAssistantRunIdOrderByCreatedAtDescIdDesc(assistantRunId).stream()
                .map(SandboxService::toSessionView)
                .toList();
    }

    public SandboxExecutionView executeCode(
            long sessionId, long ownerUserId, boolean admin, String code, String language) {
        requireEnabled();
        SandboxSessionEntity session = requireAccessibleSession(sessionId, ownerUserId, admin);
        requireActive(session);
        String validCode = validateCode(code);
        String normalizedLanguage = normalizeLanguage(language);
        requireProviderCredentials();
        long startedNanos = System.nanoTime();
        SandboxCodeResult result;
        try {
            result = client.runCode(
                    requireSandboxId(session),
                    session.getEnvdAccessToken(),
                    session.getTrafficAccessToken(),
                    session.getDomain(),
                    validCode,
                    normalizedLanguage,
                    null,
                    null,
                    settings.maxOutputChars());
        } catch (DomainException exception) {
            executionRepository.save(failedExecution(
                    session,
                    SandboxExecutionMode.CODE,
                    normalizedLanguage,
                    validCode,
                    exception,
                    elapsedMillis(startedNanos)));
            throw exception;
        }
        Instant now = clock.instant();
        SandboxExecutionStatus status =
                result.error() == null ? SandboxExecutionStatus.SUCCEEDED : SandboxExecutionStatus.FAILED;
        SandboxExecutionEntity entity = new SandboxExecutionEntity(
                session.getId(),
                session.getOwnerUserId(),
                SandboxExecutionMode.CODE,
                normalizedLanguage,
                validCode,
                status,
                result.stdout(),
                result.stderr(),
                writeJson(result.results()),
                null,
                result.error() == null ? null : writeJson(result.error()),
                elapsedMillis(startedNanos),
                false,
                result.stdoutTruncated(),
                result.stderrTruncated(),
                result.executionCount(),
                now);
        session.touch(now);
        sessionRepository.save(session);
        return toExecutionView(executionRepository.save(entity));
    }

    public SandboxExecutionView executeCommand(
            long sessionId, long ownerUserId, boolean admin, String command) {
        requireEnabled();
        SandboxSessionEntity session = requireAccessibleSession(sessionId, ownerUserId, admin);
        requireActive(session);
        String validCommand = validateCommand(command);
        requireProviderCredentials();
        int timeoutSeconds = settings.effectiveCommandTimeoutSeconds();
        String script = SandboxCommandScript.build(
                objectMapper, validCommand, timeoutSeconds, settings.maxOutputChars());
        long startedNanos = System.nanoTime();
        SandboxCodeResult result;
        try {
            result = client.runCode(
                    requireSandboxId(session),
                    session.getEnvdAccessToken(),
                    session.getTrafficAccessToken(),
                    session.getDomain(),
                    script,
                    "python",
                    null,
                    null,
                    settings.commandResponseCharLimit());
        } catch (DomainException exception) {
            executionRepository.save(failedExecution(
                    session,
                    SandboxExecutionMode.COMMAND,
                    null,
                    validCommand,
                    exception,
                    elapsedMillis(startedNanos)));
            throw exception;
        }
        Instant now = clock.instant();
        long durationMs = elapsedMillis(startedNanos);
        if (result.error() != null) {
            SandboxExecutionEntity failed = new SandboxExecutionEntity(
                    session.getId(),
                    session.getOwnerUserId(),
                    SandboxExecutionMode.COMMAND,
                    null,
                    validCommand,
                    SandboxExecutionStatus.FAILED,
                    result.stdout(),
                    result.stderr(),
                    writeJson(result.results()),
                    null,
                    writeJson(result.error()),
                    durationMs,
                    false,
                    result.stdoutTruncated(),
                    result.stderrTruncated(),
                    result.executionCount(),
                    now);
            session.touch(now);
            sessionRepository.save(session);
            return toExecutionView(executionRepository.save(failed));
        }
        CommandPayload payload;
        try {
            payload = parseCommandPayload(result.stdout(), timeoutSeconds);
        } catch (DomainException exception) {
            executionRepository.save(failedExecution(
                    session,
                    SandboxExecutionMode.COMMAND,
                    null,
                    validCommand,
                    exception,
                    durationMs));
            throw exception;
        }
        boolean failed = payload.timedOut() || payload.exitCode() == null || payload.exitCode() != 0;
        SandboxExecutionStatus status = failed ? SandboxExecutionStatus.FAILED : SandboxExecutionStatus.SUCCEEDED;
        String errorJson = failed ? commandErrorJson(payload, timeoutSeconds) : null;
        SandboxExecutionEntity entity = new SandboxExecutionEntity(
                session.getId(),
                session.getOwnerUserId(),
                SandboxExecutionMode.COMMAND,
                null,
                validCommand,
                status,
                payload.stdout(),
                payload.stderr(),
                writeJson(result.results()),
                payload.exitCode(),
                errorJson,
                durationMs,
                payload.timedOut(),
                payload.stdoutTruncated(),
                payload.stderrTruncated(),
                result.executionCount(),
                now);
        session.touch(now);
        sessionRepository.save(session);
        return toExecutionView(executionRepository.save(entity));
    }

    public SandboxFileContent readFile(
            long sessionId, long ownerUserId, boolean admin, String path) {
        requireEnabled();
        SandboxSessionEntity session = requireAccessibleSession(sessionId, ownerUserId, admin);
        requireActive(session);
        String validPath = validatePath(path);
        requireProviderCredentials();
        String content = client.readFile(
                requireSandboxId(session),
                session.getEnvdAccessToken(),
                session.getTrafficAccessToken(),
                session.getDomain(),
                validPath);
        session.touch(clock.instant());
        sessionRepository.save(session);
        return new SandboxFileContent(validPath, content);
    }

    public SandboxFileWriteResult writeFile(
            long sessionId, long ownerUserId, boolean admin, String path, String content) {
        requireEnabled();
        SandboxSessionEntity session = requireAccessibleSession(sessionId, ownerUserId, admin);
        requireActive(session);
        String validPath = validatePath(path);
        if (content == null) {
            throw new ValidationException("INVALID_SANDBOX_FILE_CONTENT", "File content is required.");
        }
        int bytes = content.getBytes(StandardCharsets.UTF_8).length;
        if (bytes > settings.maxFileBytes()) {
            throw new ValidationException(
                    "SANDBOX_FILE_TOO_LARGE",
                    "File content must not exceed " + settings.maxFileBytes() + " bytes.");
        }
        requireProviderCredentials();
        int bytesWritten = client.writeFile(
                requireSandboxId(session),
                session.getEnvdAccessToken(),
                session.getTrafficAccessToken(),
                session.getDomain(),
                validPath,
                content);
        session.touch(clock.instant());
        sessionRepository.save(session);
        return new SandboxFileWriteResult(validPath, bytesWritten);
    }

    @Transactional(readOnly = true)
    public PageResult<SandboxExecutionView> listExecutions(
            long sessionId, long ownerUserId, boolean admin, int page, int size) {
        requireEnabled();
        validatePage(page, size);
        requireAccessibleSession(sessionId, ownerUserId, admin);
        Page<SandboxExecutionEntity> result = executionRepository.findBySessionId(
                sessionId,
                PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
        return new PageResult<>(
                result.getContent().stream().map(this::toExecutionView).toList(),
                page,
                size,
                result.getTotalElements());
    }

    public SandboxCleanupResult cleanupExpiredSessions() {
        if (!settings.enabled()) {
            return new SandboxCleanupResult(0, 0);
        }
        List<SandboxSessionEntity> expired = sessionRepository
                .findByStateInAndExpiresAtLessThanEqualOrderByIdAsc(
                        EXPIRABLE_STATES, clock.instant(), PageRequest.of(0, settings.cleanupBatchSize()));
        int cleaned = 0;
        int failed = 0;
        for (SandboxSessionEntity session : expired) {
            try {
                if (session.getSandboxId() != null) {
                    requireProviderCredentials();
                    client.killSandbox(session.getSandboxId());
                }
                session.markStopped(clock.instant());
                sessionRepository.save(session);
                cleaned++;
            } catch (DomainException exception) {
                failed++;
                LOG.warn(
                        "Sandbox cleanup failed sessionId={} sandboxId={} code={}",
                        session.getId(),
                        session.getSandboxId(),
                        exception.code());
            }
        }
        return new SandboxCleanupResult(cleaned, failed);
    }

    private SandboxSessionEntity requireAccessibleSession(long sessionId, long ownerUserId, boolean admin) {
        SandboxSessionEntity session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new NotFoundException(
                        "SANDBOX_SESSION_NOT_FOUND", "Sandbox session was not found."));
        if (!admin && session.getOwnerUserId() != ownerUserId) {
            throw new ForbiddenException(
                    "SANDBOX_SESSION_ACCESS_DENIED", "You do not have access to this sandbox session.");
        }
        return session;
    }

    private Optional<SandboxSessionEntity> findActiveAssistantSession(long ownerUserId, long assistantRunId) {
        return sessionRepository.findFirstByAssistantRunIdAndOwnerUserIdAndStateOrderByCreatedAtDescIdDesc(
                assistantRunId, ownerUserId, SandboxSessionState.ACTIVE);
    }

    private static void requireAssistantRunId(long assistantRunId) {
        if (assistantRunId <= 0) {
            throw new ValidationException(
                    "INVALID_SANDBOX_ASSISTANT_RUN", "assistantRunId must be positive.");
        }
    }

    private static void requireActive(SandboxSessionEntity session) {
        if (session.getState() != SandboxSessionState.ACTIVE) {
            throw new ConflictException(
                    "SANDBOX_SESSION_STATE_CONFLICT", "The sandbox session is not active.");
        }
    }

    private static String requireSandboxId(SandboxSessionEntity session) {
        String sandboxId = session.getSandboxId();
        if (!StringUtils.hasText(sandboxId)) {
            throw new ConflictException(
                    "SANDBOX_SESSION_STATE_CONFLICT", "Sandbox session has no sandbox id.");
        }
        return sandboxId;
    }

    private void requireEnabled() {
        if (!settings.enabled()) {
            throw new SandboxDomainException("SANDBOX_NOT_CONFIGURED", "Sandbox integration is not enabled.");
        }
    }

    private void requireProviderCredentials() {
        if (settings.authMode() == SandboxAuthMode.API_KEY) {
            apiKeyProvider.requireApiKey();
        } else {
            agsCredentialProvider.requireCredentials();
        }
    }

    private void validateTimeout(int timeoutSeconds) {
        if (timeoutSeconds < 1 || timeoutSeconds > settings.maxTimeoutSeconds()) {
            throw new ValidationException(
                    "INVALID_SANDBOX_TIMEOUT",
                    "timeoutSeconds must be between 1 and " + settings.maxTimeoutSeconds() + ".");
        }
    }

    private String normalizeTemplate(String templateOverride) {
        String template = StringUtils.hasText(templateOverride)
                ? templateOverride.strip()
                : settings.defaultTemplate();
        if (template.length() > MAX_TEMPLATE_LENGTH) {
            throw new ValidationException(
                    "INVALID_SANDBOX_TEMPLATE", "template must not exceed 200 characters.");
        }
        return template;
    }

    private String validateCode(String code) {
        if (!StringUtils.hasText(code)) {
            throw new ValidationException("INVALID_SANDBOX_CODE", "code is required.");
        }
        if (code.length() > settings.maxCodeLength()) {
            throw new ValidationException(
                    "INVALID_SANDBOX_CODE",
                    "code must not exceed " + settings.maxCodeLength() + " characters.");
        }
        return code;
    }

    private String validateCommand(String command) {
        if (!StringUtils.hasText(command)) {
            throw new ValidationException("INVALID_SANDBOX_COMMAND", "command is required.");
        }
        if (command.length() > settings.maxCommandLength()) {
            throw new ValidationException(
                    "INVALID_SANDBOX_COMMAND",
                    "command must not exceed " + settings.maxCommandLength() + " characters.");
        }
        return command;
    }

    private String normalizeLanguage(String language) {
        if (!StringUtils.hasText(language)) {
            return null;
        }
        String normalized = language.strip();
        if (normalized.length() > MAX_LANGUAGE_LENGTH) {
            throw new ValidationException(
                    "INVALID_SANDBOX_LANGUAGE", "language must not exceed " + MAX_LANGUAGE_LENGTH + " characters.");
        }
        return normalized;
    }

    private String validatePath(String path) {
        if (!StringUtils.hasText(path)) {
            throw new ValidationException("INVALID_SANDBOX_FILE_PATH", "File path is required.");
        }
        if (path.length() > MAX_PATH_LENGTH) {
            throw new ValidationException(
                    "INVALID_SANDBOX_FILE_PATH", "File path must not exceed " + MAX_PATH_LENGTH + " characters.");
        }
        return path;
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException(
                    "INVALID_PAGE_SIZE", "Page size must be between 1 and " + MAX_PAGE_SIZE + ".");
        }
    }

    private static SandboxSessionState parseStateFilter(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return SandboxSessionState.valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ValidationException(
                    "INVALID_SANDBOX_SESSION_STATE", "Unknown sandbox session state filter.");
        }
    }

    private SandboxExecutionEntity failedExecution(
            SandboxSessionEntity session,
            SandboxExecutionMode mode,
            String language,
            String input,
            DomainException exception,
            long durationMs) {
        ObjectNode error = objectMapper.createObjectNode();
        error.put("code", exception.code());
        String message = exception.getMessage();
        error.put("message", message == null ? "Sandbox execution failed." : message);
        boolean timedOut = "SANDBOX_EXECUTION_TIMEOUT".equals(exception.code());
        return new SandboxExecutionEntity(
                session.getId(),
                session.getOwnerUserId(),
                mode,
                language,
                input,
                SandboxExecutionStatus.FAILED,
                null,
                null,
                null,
                null,
                writeJson(error),
                durationMs,
                timedOut,
                false,
                false,
                null,
                clock.instant());
    }

    private CommandPayload parseCommandPayload(String stdout, int timeoutSeconds) {
        String payloadJson = null;
        if (stdout != null) {
            for (String line : stdout.split("\\R")) {
                if (line.startsWith(SandboxCommandScript.RESULT_SENTINEL)) {
                    payloadJson = line.substring(SandboxCommandScript.RESULT_SENTINEL.length());
                }
            }
        }
        if (payloadJson == null) {
            throw new SandboxDomainException(
                    "SANDBOX_COMMAND_RESULT_INVALID", "Sandbox command did not produce a parsable result.");
        }
        JsonNode payload;
        try {
            payload = objectMapper.readTree(payloadJson);
        } catch (JacksonException exception) {
            throw new SandboxDomainException(
                    "SANDBOX_COMMAND_RESULT_INVALID", "Sandbox command result is not valid JSON.", exception);
        }
        if (payload == null || !payload.isObject()) {
            throw new SandboxDomainException(
                    "SANDBOX_COMMAND_RESULT_INVALID", "Sandbox command result must be a JSON object.");
        }
        String commandStdout = requiredString(payload, "stdout");
        String commandStderr = requiredString(payload, "stderr");
        JsonNode exitNode = payload.get("exitCode");
        Integer exitCode = null;
        if (exitNode != null && !exitNode.isNull()) {
            if (!exitNode.isIntegralNumber()) {
                throw new SandboxDomainException(
                        "SANDBOX_COMMAND_RESULT_INVALID", "Sandbox command exitCode must be an integer.");
            }
            exitCode = exitNode.intValue();
        }
        boolean timedOut = requiredBoolean(payload, "timedOut");
        boolean stdoutTruncated = requiredBoolean(payload, "stdoutTruncated");
        boolean stderrTruncated = requiredBoolean(payload, "stderrTruncated");
        return new CommandPayload(commandStdout, commandStderr, exitCode, timedOut, stdoutTruncated, stderrTruncated);
    }

    private static String requiredString(JsonNode payload, String field) {
        JsonNode node = payload.get(field);
        if (node == null || !node.isString()) {
            throw new SandboxDomainException(
                    "SANDBOX_COMMAND_RESULT_INVALID", "Sandbox command result is missing " + field + ".");
        }
        return node.stringValue();
    }

    private static boolean requiredBoolean(JsonNode payload, String field) {
        JsonNode node = payload.get(field);
        if (node == null || !node.isBoolean()) {
            throw new SandboxDomainException(
                    "SANDBOX_COMMAND_RESULT_INVALID", "Sandbox command result is missing " + field + ".");
        }
        return node.booleanValue();
    }

    private String commandErrorJson(CommandPayload payload, int timeoutSeconds) {
        ObjectNode error = objectMapper.createObjectNode();
        if (payload.timedOut()) {
            error.put("name", "CommandTimeout");
            error.put("value", "Command timed out after " + timeoutSeconds + " seconds.");
        } else {
            error.put("name", "NonZeroExit");
            error.put("value", "Command exited with code " + payload.exitCode() + ".");
        }
        return writeJson(error);
    }

    private SandboxExecutionView toExecutionView(SandboxExecutionEntity entity) {
        return new SandboxExecutionView(
                entity.getId(),
                entity.getSessionId(),
                entity.getOwnerUserId(),
                entity.getMode(),
                entity.getLanguage(),
                entity.getInputText(),
                entity.getStatus(),
                entity.getStdout(),
                entity.getStderr(),
                parseStoredResults(entity.getResultJson()),
                parseStoredJson(entity.getErrorJson()),
                entity.getExitCode(),
                entity.isTimedOut(),
                entity.getExecutionCount(),
                entity.getDurationMs(),
                entity.isStdoutTruncated(),
                entity.isStderrTruncated(),
                entity.getCreatedAt());
    }

    private List<JsonNode> parseStoredResults(String json) {
        JsonNode node = parseStoredJson(json);
        if (node == null || node.isNull()) {
            return List.of();
        }
        if (!node.isArray()) {
            throw new IllegalStateException("Stored sandbox execution result JSON must be an array.");
        }
        List<JsonNode> results = new ArrayList<>();
        for (JsonNode item : node) {
            results.add(item);
        }
        return List.copyOf(results);
    }

    private JsonNode parseStoredJson(String json) {
        if (!StringUtils.hasText(json)) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Stored sandbox execution JSON is invalid.", exception);
        }
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Sandbox execution result could not be serialized.", exception);
        }
    }

    private static SandboxSessionView toSessionView(SandboxSessionEntity session) {
        return new SandboxSessionView(
                session.getId(),
                session.getOwnerUserId(),
                session.getRuntimeRunId(),
                session.getAssistantRunId(),
                session.getProvider(),
                session.getTemplate(),
                session.getSandboxId(),
                session.getState(),
                session.getExpiresAt(),
                session.getLastUsedAt(),
                session.getCreatedAt(),
                session.getUpdatedAt(),
                session.getErrorCode(),
                session.getErrorMessage());
    }

    private static long elapsedMillis(long startedNanos) {
        return Math.max(0, (System.nanoTime() - startedNanos) / 1_000_000L);
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private record CommandPayload(
            String stdout,
            String stderr,
            Integer exitCode,
            boolean timedOut,
            boolean stdoutTruncated,
            boolean stderrTruncated) {
    }
}
