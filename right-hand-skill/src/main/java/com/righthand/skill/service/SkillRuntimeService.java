package com.righthand.skill.service;

import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.skill.infrastructure.persistence.SkillEntity;
import com.righthand.skill.infrastructure.persistence.SkillInputRequestEntity;
import com.righthand.skill.infrastructure.persistence.SkillInputRequestRepository;
import com.righthand.skill.infrastructure.persistence.SkillRepository;
import com.righthand.skill.infrastructure.persistence.SkillRunEventEntity;
import com.righthand.skill.infrastructure.persistence.SkillRunEventRepository;
import com.righthand.skill.infrastructure.persistence.SkillVersionEntity;
import com.righthand.skill.infrastructure.persistence.SkillVersionRepository;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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

@Service
public class SkillRuntimeService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_EVENT_PAGE_SIZE = 200;
    private static final String PENDING = "PENDING";
    private static final String STATUS_PUBLISHED = "PUBLISHED";
    private static final String STATUS_ENTRYPOINT = "ENTRYPOINT";
    private static final String STATUS_PUBLIC = "PUBLIC";

    private final SkillRepository skillRepository;
    private final SkillVersionRepository versionRepository;
    private final SkillExecutionService skillExecutionService;
    private final SkillRunEventRepository eventRepository;
    private final SkillInputRequestRepository inputRequestRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public SkillRuntimeService(
            SkillRepository skillRepository,
            SkillVersionRepository versionRepository,
            SkillExecutionService skillExecutionService,
            SkillRunEventRepository eventRepository,
            SkillInputRequestRepository inputRequestRepository,
            ObjectMapper objectMapper,
            Clock clock) {
        this.skillRepository = skillRepository;
        this.versionRepository = versionRepository;
        this.skillExecutionService = skillExecutionService;
        this.eventRepository = eventRepository;
        this.inputRequestRepository = inputRequestRepository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResult<SkillLifecycleViews.SkillCatalogEntryView> catalog(
            int page, int size, LocalPrincipal actor) {
        validatePage(page, size);
        Specification<SkillEntity> spec = (root, query, cb) -> cb.and(
                cb.isNull(root.get("deletedAt")),
                cb.equal(root.get("status"), STATUS_PUBLISHED),
                cb.equal(root.get("invocationScope"), STATUS_ENTRYPOINT),
                cb.isNotNull(root.get("currentVersionId")),
                cb.or(
                        cb.equal(root.get("visibility"), STATUS_PUBLIC),
                        cb.equal(root.get("ownerUserId"), actor.id())));
        Page<SkillEntity> result = skillRepository.findAll(
                spec, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id")));
        List<SkillLifecycleViews.SkillCatalogEntryView> items = result.getContent().stream()
                .map(this::toCatalogEntry)
                .filter(Objects::nonNull)
                .toList();
        return new PageResult<>(items, page, size, result.getTotalElements());
    }

    @Transactional
    public SkillLifecycleViews.SkillRuntimeRunView invoke(
            String skillCode,
            String modelCode,
            String clientRequestId,
            String input,
            List<SkillInputValue> inputValues,
            LocalPrincipal actor) {
        SkillEntity skill = requireCallableSkill(skillCode, actor);
        SkillVersionEntity version = versionRepository.findById(skill.getCurrentVersionId())
                .orElseThrow(() -> new IllegalStateException("Current skill version is missing: " + skill.getId()));
        String effectiveModelCode = StringUtils.hasText(modelCode)
                ? modelCode.trim()
                : manifestText(version.getManifestJson(), "defaultModelCode");
        if (!StringUtils.hasText(effectiveModelCode)) {
            throw new ValidationException("SKILL_MODEL_REQUIRED", "modelCode is required for this skill.");
        }
        SkillRunView run = skillExecutionService.complete(
                version.getId(), effectiveModelCode, input, clientRequestId,
                inputValues == null ? List.of() : inputValues, actor);
        syncRun(run);
        return runtimeView(run);
    }

    @Transactional
    public SkillLifecycleViews.SkillRuntimeRunView respond(
            long runId,
            Long requestId,
            String contextVersion,
            String schemaDigest,
            List<SkillInputValue> values,
            LocalPrincipal actor) {
        skillExecutionService.getRun(runId, actor);
        SkillInputRequestEntity pending = inputRequestRepository
                .findFirstByRunIdAndStatusOrderByIdDesc(runId, PENDING).orElse(null);
        if (pending != null) {
            if (requestId != null && pending.getId().longValue() != requestId) {
                throw new ConflictException(
                        "SKILL_INPUT_REQUEST_CONFLICT", "The input request does not match the pending request.");
            }
            if (contextVersion != null && !pending.getContextVersion().equals(contextVersion)) {
                throw new ConflictException(
                        "SKILL_INPUT_CONTEXT_CONFLICT", "The input context version does not match.");
            }
            if (schemaDigest != null && !pending.getSchemaDigest().equals(schemaDigest)) {
                throw new ConflictException(
                        "SKILL_INPUT_SCHEMA_CONFLICT", "The input schema digest does not match.");
            }
        }
        SkillRunView run = skillExecutionService.provideInput(
                runId, values == null ? List.of() : values, actor);
        syncRun(run);
        return runtimeView(run);
    }

    @Transactional(readOnly = true)
    public SkillLifecycleViews.SkillRuntimeRunView getRun(long runId, LocalPrincipal actor) {
        return runtimeView(skillExecutionService.getRun(runId, actor));
    }

    @Transactional(readOnly = true)
    public PageResult<SkillLifecycleViews.SkillRuntimeRunView> history(
            int page, int size, Long skillId, String status, LocalPrincipal actor) {
        PageResult<SkillRunView> runs = skillExecutionService.searchRuns(
                skillId, actor.id(), status, page, size);
        List<SkillLifecycleViews.SkillRuntimeRunView> items = runs.items().stream()
                .map(this::runtimeView)
                .toList();
        return new PageResult<>(items, page, size, runs.total());
    }

    @Transactional
    public SkillLifecycleViews.SkillRuntimeRunView cancel(long runId, LocalPrincipal actor) {
        SkillRunView run = skillExecutionService.cancel(runId, actor);
        syncRun(run);
        return runtimeView(run);
    }

    @Transactional(readOnly = true)
    public SkillLifecycleViews.SkillRunEventSlice listEvents(
            long runId, long afterSeq, int limit, LocalPrincipal actor) {
        if (afterSeq < 0) {
            throw new ValidationException("INVALID_AFTER_SEQ", "afterSeq must not be negative.");
        }
        if (limit < 1 || limit > MAX_EVENT_PAGE_SIZE) {
            throw new ValidationException(
                    "INVALID_EVENT_PAGE_SIZE", "Event page size must be between 1 and 200.");
        }
        skillExecutionService.getRun(runId, actor);
        List<SkillRunEventEntity> events = eventRepository
                .findByRunIdAndSeqGreaterThanOrderBySeqAsc(runId, afterSeq, PageRequest.of(0, limit + 1));
        boolean hasMore = events.size() > limit;
        List<SkillLifecycleViews.SkillRunEventView> items = events.stream()
                .limit(limit)
                .map(SkillRuntimeService::toEventView)
                .toList();
        long nextAfterSeq = items.isEmpty() ? afterSeq : items.getLast().seq();
        return new SkillLifecycleViews.SkillRunEventSlice(items, hasMore, nextAfterSeq);
    }

    private SkillEntity requireCallableSkill(String skillCode, LocalPrincipal actor) {
        if (!StringUtils.hasText(skillCode)) {
            throw new ValidationException("SKILL_CODE_REQUIRED", "skillCode is required.");
        }
        SkillEntity skill = skillRepository.findByCode(skillCode.trim())
                .filter(candidate -> candidate.getDeletedAt() == null)
                .filter(candidate -> STATUS_PUBLISHED.equals(candidate.getStatus()))
                .filter(candidate -> STATUS_ENTRYPOINT.equals(candidate.getInvocationScope()))
                .filter(candidate -> candidate.getCurrentVersionId() != null)
                .orElseThrow(() -> new NotFoundException("SKILL_NOT_FOUND", "Skill was not found."));
        if (!STATUS_PUBLIC.equals(skill.getVisibility())
                && !Objects.equals(skill.getOwnerUserId(), actor.id())
                && !actor.isAdmin()) {
            throw new NotFoundException("SKILL_NOT_FOUND", "Skill was not found.");
        }
        return skill;
    }

    private SkillLifecycleViews.SkillCatalogEntryView toCatalogEntry(SkillEntity skill) {
        if (skill.getCurrentVersionId() == null) {
            return null;
        }
        SkillVersionEntity version = versionRepository.findById(skill.getCurrentVersionId()).orElse(null);
        if (version == null || version.isTrial()) {
            return null;
        }
        return new SkillLifecycleViews.SkillCatalogEntryView(
                skill.getId(), skill.getCode(), skill.getName(), skill.getDescription(),
                skill.getIconUrl(), version.getId(), version.getVersion(),
                manifestText(version.getManifestJson(), "defaultModelCode"),
                manifestStringList(version.getManifestJson(), "selectableModelCodes"));
    }

    private void syncRun(SkillRunView run) {
        List<SkillRunEventEntity> events = eventRepository.findByRunIdOrderBySeqAsc(run.id());
        if (events.isEmpty()) {
            appendEvent(run, "run.started", Map.of());
        }
        boolean waiting = "WAITING_INPUT".equals(run.status());
        if (waiting) {
            ensurePendingInput(run);
            if (events.stream().noneMatch(event -> "input.required".equals(event.getEventType()))) {
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("missingInputs", run.missingInputs());
                appendEvent(run, "input.required", payload);
            }
        } else {
            inputRequestRepository.findFirstByRunIdAndStatusOrderByIdDesc(run.id(), PENDING)
                    .ifPresent(request -> {
                        request.markResponded(clock.instant());
                        inputRequestRepository.save(request);
                    });
        }
        String terminalEvent = switch (run.status()) {
            case "SUCCEEDED" -> "run.succeeded";
            case "FAILED" -> "run.failed";
            case "CANCELLED" -> "run.cancelled";
            default -> null;
        };
        if (terminalEvent != null
                && events.stream().noneMatch(event -> terminalEvent.equals(event.getEventType()))) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("status", run.status());
            if (run.errorCode() != null) {
                payload.put("errorCode", run.errorCode());
            }
            appendEvent(run, terminalEvent, payload);
        }
    }

    private void ensurePendingInput(SkillRunView run) {
        if (inputRequestRepository.findFirstByRunIdAndStatusOrderByIdDesc(run.id(), PENDING).isPresent()) {
            return;
        }
        SkillVersionEntity version = versionRepository.findById(run.skillVersionId())
                .orElseThrow(() -> new IllegalStateException(
                        "Skill version disappeared: " + run.skillVersionId()));
        List<Map<String, Object>> questions = new ArrayList<>();
        for (String name : run.missingInputs()) {
            Map<String, Object> question = new LinkedHashMap<>();
            question.put("name", name);
            question.put("required", true);
            questions.add(question);
        }
        String questionsJson;
        try {
            questionsJson = objectMapper.writeValueAsString(questions);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Skill input questions could not be serialized.", exception);
        }
        inputRequestRepository.save(new SkillInputRequestEntity(
                run.id(),
                Long.toString(run.skillVersionId()),
                sha256Hex(version.getManifestJson()),
                questionsJson,
                clock.instant()));
    }

    private void appendEvent(SkillRunView run, String eventType, Map<String, Object> extra) {
        long seq = eventRepository.findMaxSeq(run.id()) + 1L;
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("runId", run.id());
        payload.put("status", run.status());
        payload.put("skillId", run.skillId());
        payload.put("skillVersionId", run.skillVersionId());
        payload.putAll(extra);
        String payloadJson;
        try {
            payloadJson = objectMapper.writeValueAsString(payload);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Skill run event could not be serialized.", exception);
        }
        eventRepository.save(new SkillRunEventEntity(run.id(), seq, eventType, payloadJson, clock.instant()));
    }

    private SkillLifecycleViews.SkillRuntimeRunView runtimeView(SkillRunView run) {
        SkillInputRequestEntity pending = inputRequestRepository
                .findFirstByRunIdAndStatusOrderByIdDesc(run.id(), PENDING).orElse(null);
        return new SkillLifecycleViews.SkillRuntimeRunView(
                run, pending == null ? null : toInputRequestView(pending));
    }

    private SkillLifecycleViews.SkillInputRequestView toInputRequestView(SkillInputRequestEntity entity) {
        List<SkillLifecycleViews.SkillInputQuestion> questions = new ArrayList<>();
        try {
            JsonNode root = objectMapper.readTree(entity.getQuestionsJson());
            if (root != null && root.isArray()) {
                for (JsonNode question : root) {
                    String name = question.get("name") == null ? "" : question.get("name").stringValue();
                    boolean required = question.get("required") == null || question.get("required").booleanValue();
                    questions.add(new SkillLifecycleViews.SkillInputQuestion(name, required));
                }
            }
        } catch (JacksonException exception) {
            throw new IllegalStateException("Stored skill input questions are not valid JSON.", exception);
        }
        return new SkillLifecycleViews.SkillInputRequestView(
                entity.getId(), entity.getRunId(), entity.getContextVersion(), entity.getSchemaDigest(),
                questions, entity.getStatus(), entity.getCreatedAt(), entity.getRespondedAt());
    }

    private static SkillLifecycleViews.SkillRunEventView toEventView(SkillRunEventEntity event) {
        return new SkillLifecycleViews.SkillRunEventView(
                event.getSeq(), event.getEventType(), event.getPayloadJson(), event.getCreatedAt());
    }

    private String manifestText(String manifestJson, String field) {
        JsonNode root = readTree(manifestJson);
        JsonNode value = root == null ? null : root.get(field);
        return value != null && value.isString() ? value.stringValue() : null;
    }

    private List<String> manifestStringList(String manifestJson, String field) {
        JsonNode root = readTree(manifestJson);
        JsonNode value = root == null ? null : root.get(field);
        if (value == null || !value.isArray()) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        value.forEach(item -> {
            if (item.isString()) {
                result.add(item.stringValue());
            }
        });
        return result;
    }

    private JsonNode readTree(String value) {
        try {
            return objectMapper.readTree(value);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Stored skill manifest is not valid JSON.", exception);
        }
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }
}
