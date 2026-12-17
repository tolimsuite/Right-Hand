package com.righthand.studio.service.generation;

import com.righthand.billing.service.account.BillingService;
import com.righthand.communal.event.ImageGenerationCancelledEvent;
import com.righthand.communal.event.ImageGenerationCompletedEvent;
import com.righthand.communal.event.ImageGenerationFailedEvent;
import com.righthand.communal.page.PageResult;
import com.righthand.generation.service.task.ImageGenerationService;
import com.righthand.generation.service.task.ImageGenerationView;
import com.righthand.generation.service.task.SubmitImageGenerationCommand;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.model.service.model.AvailableModelView;
import com.righthand.model.service.model.ImageModelSpec;
import com.righthand.model.service.model.ModelCatalogService;
import com.righthand.model.service.model.TextModelSpec;
import com.righthand.provider.core.text.TextProviderClient;
import com.righthand.provider.core.text.TextProviderException;
import com.righthand.provider.core.text.TextProviderMessage;
import com.righthand.provider.core.text.TextProviderRequest;
import com.righthand.provider.core.text.TextProviderResult;
import com.righthand.studio.entity.StudioGenerationJobEntity;
import com.righthand.studio.repository.StudioGenerationJobRepository;
import com.righthand.studio.service.episode.StudioEpisodeReference;
import com.righthand.studio.service.event.StudioGenerationJobEventService;
import com.righthand.studio.service.stage.StudioStage;
import com.righthand.studio.service.stage.StudioStageView;
import com.righthand.studio.service.work.StudioService;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.DomainException;
import com.righthand.support.error.ForbiddenException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import com.righthand.support.pagination.PageValidator;
import com.righthand.support.pagination.PageValidator;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class StudioGenerationService {
    private static final Logger LOG = LoggerFactory.getLogger(StudioGenerationService.class);
    private static final String BILLING_BIZ_TYPE = "STUDIO_GENERATION";
    private static final String UNSUPPORTED_ARTIFACT_TYPE_CODE = "STUDIO_ARTIFACT_TYPE_UNSUPPORTED";
    private static final String UNSUPPORTED_ARTIFACT_TYPE_MESSAGE =
            "No studio artifact generator supports this artifact type.";
    private static final String CANCELLED_ERROR_CODE = "STUDIO_GENERATION_CANCELLED";
    private static final String CANCELLED_ERROR_MESSAGE = "Studio generation job was cancelled.";
    private static final String NOT_RETRYABLE_ERROR_CODE = "STUDIO_GENERATION_JOB_NOT_RETRYABLE";
    private static final String NOT_RETRYABLE_ERROR_MESSAGE =
            "Studio generation job can only be retried when it has failed or been cancelled.";
    private static final int MAX_RESULT_TEXT_LENGTH = 100_000;
    private static final int MAX_ERROR_MESSAGE_LENGTH = 500;
    private static final BigDecimal ZERO_COST = BigDecimal.ZERO.setScale(4);

    private final StudioGenerationJobRepository jobRepository;
    private final StudioService studioService;
    private final ModelCatalogService modelCatalogService;
    private final BillingService billingService;
    private final ImageGenerationService imageGenerationService;
    private final StudioGenerationJobEventService eventService;
    private final List<TextProviderClient> textProviderClients;
    private final List<StudioArtifactGenerator> artifactGenerators;
    private final ObjectMapper objectMapper;
    private final Environment environment;
    private final Clock clock;
    private final TransactionTemplate transactions;

    public StudioGenerationService(
            StudioGenerationJobRepository jobRepository,
            StudioService studioService,
            ModelCatalogService modelCatalogService,
            BillingService billingService,
            ImageGenerationService imageGenerationService,
            StudioGenerationJobEventService eventService,
            List<TextProviderClient> textProviderClients,
            List<StudioArtifactGenerator> artifactGenerators,
            ObjectMapper objectMapper,
            Environment environment,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.jobRepository = jobRepository;
        this.studioService = studioService;
        this.modelCatalogService = modelCatalogService;
        this.billingService = billingService;
        this.imageGenerationService = imageGenerationService;
        this.eventService = eventService;
        this.textProviderClients = textProviderClients;
        this.artifactGenerators = artifactGenerators;
        this.objectMapper = objectMapper;
        this.environment = environment;
        this.clock = clock;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    public StudioGenerationJobView submitJob(
            long episodeId, StudioGenerationJobCommand command, LocalPrincipal actor) {
        NormalizedRequest request = normalize(command);
        StudioEpisodeReference episode = studioService.requireEpisodeForGeneration(episodeId, actor);
        Optional<StudioGenerationJobEntity> existing = jobRepository
                .findByOwnerUserIdAndClientRequestId(episode.ownerUserId(), request.clientRequestId());
        if (existing.isPresent()) {
            return replayOrConflict(existing.get(), episodeId, request);
        }
        return switch (request.artifactType()) {
            case TEXT -> submitTextJob(episode, request);
            case IMAGE -> submitImageJob(episode, request);
            case VIDEO, AUDIO, COMPOSITE -> submitGenericJob(episode, request);
        };
    }

    @Transactional(readOnly = true)
    public StudioGenerationJobView getJob(long jobId, LocalPrincipal actor) {
        StudioGenerationJobEntity job = jobRepository.findById(jobId)
                .orElseThrow(StudioGenerationService::jobNotFound);
        authorizeJob(job, actor);
        return toView(job);
    }

    @Transactional(readOnly = true)
    public PageResult<StudioGenerationJobView> listJobs(
            long episodeId, int page, int size, LocalPrincipal actor) {
        validatePage(page, size);
        StudioEpisodeReference episode = studioService.requireEpisodeForGeneration(episodeId, actor);
        Page<StudioGenerationJobEntity> result = jobRepository
                .findByEpisodeIdOrderByCreatedAtDescIdDesc(episode.id(), PageRequest.of(page, size));
        return new PageResult<>(
                result.stream().map(this::toView).toList(),
                page,
                size,
                result.getTotalElements());
    }

    @Transactional
    public void applyImageGenerationCompleted(ImageGenerationCompletedEvent event) {
        StudioGenerationJobEntity job = jobRepository.findByGenerationTaskIdForUpdate(event.taskId())
                .orElse(null);
        if (job == null || isTerminal(job.getStatus())) {
            return;
        }
        ImageGenerationView task = imageGenerationService.getTask(
                event.taskId(), ownerPrincipal(job.getOwnerUserId()));
        Instant now = clock.instant();
        job.markDelegatedSucceeded(
                event.assetId(),
                imageResultJson(event.assetId(), task.resultUrl()),
                task.actualCost(),
                now);
        applyGeneratedStage(job);
        jobRepository.save(job);
        eventService.append(job, "SUCCEEDED", now);
    }

    @Transactional
    public void applyImageGenerationFailed(ImageGenerationFailedEvent event) {
        StudioGenerationJobEntity job = jobRepository.findByGenerationTaskIdForUpdate(event.taskId())
                .orElse(null);
        if (job == null || isTerminal(job.getStatus())) {
            return;
        }
        ImageGenerationView task = imageGenerationService.getTask(
                event.taskId(), ownerPrincipal(job.getOwnerUserId()));
        Instant now = clock.instant();
        job.markDelegatedFailed(
                event.errorCode(), event.errorMessage(), task.actualCost(), now);
        jobRepository.save(job);
        eventService.append(job, "FAILED", now);
    }

    @Transactional
    public void applyImageGenerationCancelled(ImageGenerationCancelledEvent event) {
        StudioGenerationJobEntity job = jobRepository.findByGenerationTaskIdForUpdate(event.taskId())
                .orElse(null);
        if (job == null || isTerminal(job.getStatus())) {
            return;
        }
        Instant now = clock.instant();
        job.markCancelled(
                CANCELLED_ERROR_CODE,
                CANCELLED_ERROR_MESSAGE,
                ZERO_COST,
                StudioGenerationBillingStatus.DELEGATED,
                now);
        jobRepository.save(job);
        eventService.append(job, "CANCELLED", now);
    }

    public StudioGenerationJobView cancelJob(long jobId, LocalPrincipal actor) {
        return transactions.execute(status -> cancelJobInTransaction(jobId, actor));
    }

    private StudioGenerationJobView cancelJobInTransaction(long jobId, LocalPrincipal actor) {
        StudioGenerationJobEntity snapshot = jobRepository.findById(jobId)
                .orElseThrow(StudioGenerationService::jobNotFound);
        authorizeJob(snapshot, actor);
        if (isTerminal(snapshot.getStatus())) {
            return toView(snapshot);
        }
        if (StudioArtifactType.IMAGE.name().equals(snapshot.getArtifactType())
                && snapshot.getGenerationTaskId() != null) {
            return cancelImageJob(snapshot, actor);
        }
        StudioGenerationJobEntity job = requireLockedJob(jobId);
        authorizeJob(job, actor);
        if (isTerminal(job.getStatus())) {
            return toView(job);
        }
        Instant now = clock.instant();
        StudioGenerationBillingStatus billingStatus = cancelDirectBilling(job);
        job.markCancelled(CANCELLED_ERROR_CODE, CANCELLED_ERROR_MESSAGE, ZERO_COST, billingStatus, now);
        jobRepository.save(job);
        eventService.append(job, "CANCELLED", now);
        return toView(job);
    }

    private StudioGenerationBillingStatus cancelDirectBilling(StudioGenerationJobEntity job) {
        if (StudioGenerationBillingStatus.FROZEN.name().equals(job.getBillingStatus())) {
            billingService.refund(
                    job.getOwnerUserId(),
                    job.getId(),
                    job.getBillingTraceId(),
                    job.getUnitCost(),
                    BILLING_BIZ_TYPE);
            return StudioGenerationBillingStatus.REFUNDED;
        }
        if (StudioGenerationBillingStatus.DELEGATED.name().equals(job.getBillingStatus())) {
            return StudioGenerationBillingStatus.DELEGATED;
        }
        return StudioGenerationBillingStatus.UNBILLED;
    }

    private StudioGenerationJobView cancelImageJob(
            StudioGenerationJobEntity snapshot, LocalPrincipal actor) {
        ImageGenerationView task = imageGenerationService.cancel(
                snapshot.getGenerationTaskId(), ownerPrincipal(snapshot.getOwnerUserId()));
        StudioGenerationJobEntity job = requireLockedJob(snapshot.getId());
        authorizeJob(job, actor);
        if (isTerminal(job.getStatus())) {
            return toView(job);
        }
        Instant now = clock.instant();
        switch (task.status()) {
            case "CANCELLED" -> {
                job.markCancelled(
                        CANCELLED_ERROR_CODE,
                        CANCELLED_ERROR_MESSAGE,
                        ZERO_COST,
                        StudioGenerationBillingStatus.DELEGATED,
                        now);
                jobRepository.save(job);
                eventService.append(job, "CANCELLED", now);
            }
            case "SUCCEEDED" -> {
                job.markDelegatedSucceeded(
                        task.resultAssetId(),
                        imageResultJson(task.resultAssetId(), task.resultUrl()),
                        task.actualCost(),
                        now);
                applyGeneratedStage(job);
                jobRepository.save(job);
                eventService.append(job, "SUCCEEDED", now);
            }
            case "FAILED" -> {
                job.markDelegatedFailed(
                        task.errorCode(), task.errorMessage(), task.actualCost(), now);
                jobRepository.save(job);
                eventService.append(job, "FAILED", now);
            }
            default -> throw new IllegalStateException(
                    "Image generation task was not terminal after cancel: taskId=" + task.id()
                            + " status=" + task.status());
        }
        return toView(job);
    }

    public StudioGenerationJobView retryJob(long jobId, LocalPrincipal actor) {
        StudioGenerationJobEntity snapshot = jobRepository.findById(jobId)
                .orElseThrow(StudioGenerationService::jobNotFound);
        authorizeJob(snapshot, actor);
        requireRetryableStatus(snapshot.getStatus());
        StudioArtifactType artifactType = StudioArtifactType.parse(snapshot.getArtifactType());
        return switch (artifactType) {
            case TEXT -> retryTextJob(snapshot, actor);
            case IMAGE -> retryImageJob(snapshot, actor);
            case VIDEO, AUDIO, COMPOSITE -> retryGenericJob(snapshot, actor, artifactType);
        };
    }

    private StudioGenerationJobView retryTextJob(
            StudioGenerationJobEntity snapshot, LocalPrincipal actor) {
        TextModelSpec model = modelCatalogService.requireTextModel(snapshot.getModelCode());
        BigDecimal unitCost = money(model.unitCost());
        PreparedGeneration prepared =
                prepareDirectRetry(snapshot.getId(), actor, model.modelCode(), unitCost);
        TextProviderResult result;
        try {
            result = invokeTextProvider(model, prepared.input());
        } catch (RuntimeException exception) {
            return completeDirectFailure(prepared, exception, "Studio text generation failed.");
        }
        return completeDirectSuccess(
                prepared, result.content(), textResultJson(result.content()), null);
    }

    private StudioGenerationJobView retryGenericJob(
            StudioGenerationJobEntity snapshot,
            LocalPrincipal actor,
            StudioArtifactType artifactType) {
        Optional<StudioArtifactGenerator> generator = findGenerator(artifactType);
        if (generator.isEmpty()) {
            PreparedGeneration prepared =
                    prepareDirectRetry(snapshot.getId(), actor, snapshot.getModelCode(), ZERO_COST);
            return completeDirectFailure(
                    prepared,
                    new StudioArtifactGenerationException(
                            UNSUPPORTED_ARTIFACT_TYPE_CODE, UNSUPPORTED_ARTIFACT_TYPE_MESSAGE),
                    "Studio artifact generation failed.");
        }
        AvailableModelView model = requireArtifactModel(artifactType, snapshot.getModelCode());
        BigDecimal unitCost = money(model.unitCost());
        PreparedGeneration prepared =
                prepareDirectRetry(snapshot.getId(), actor, model.modelCode(), unitCost);
        StudioArtifactResult result;
        try {
            result = generator.get().generate(new StudioArtifactGenerationRequest(
                    prepared.jobId(),
                    snapshot.getEpisodeId(),
                    snapshot.getOwnerUserId(),
                    StudioStage.parse(snapshot.getStage()),
                    artifactType,
                    prepared.input(),
                    snapshot.getSize(),
                    snapshot.getWorkspaceId(),
                    snapshot.getNodeId(),
                    model));
            if (result == null) {
                throw new StudioArtifactGenerationException(
                        "STUDIO_EMPTY_RESULT", "Studio artifact generator returned no result.");
            }
        } catch (RuntimeException exception) {
            return completeDirectFailure(prepared, exception, "Studio artifact generation failed.");
        }
        return completeDirectSuccess(
                prepared, result.resultText(), result.resultJson(), result.resultAssetId());
    }

    private StudioGenerationJobView retryImageJob(
            StudioGenerationJobEntity snapshot, LocalPrincipal actor) {
        ImageModelSpec model = modelCatalogService.requireImageModel(snapshot.getModelCode());
        BigDecimal unitCost = money(model.unitCost());
        Instant now = clock.instant();
        String traceId = newBillingTraceId();
        return transactions.execute(status -> {
            StudioGenerationJobEntity job = requireLockedJob(snapshot.getId());
            authorizeJob(job, actor);
            requireRetryable(job);
            job.prepareImageRetry(model.modelCode(), traceId, unitCost, now);
            ImageGenerationView task = imageGenerationService.submit(
                    new SubmitImageGenerationCommand(
                            model.modelCode(),
                            job.getInputText(),
                            job.getSize(),
                            imageIdempotencyKey(job.getId(), job.getAttemptNumber()),
                            job.getWorkspaceId(),
                            job.getNodeId()),
                    ownerPrincipal(job.getOwnerUserId()));
            if (jobRepository.existsByGenerationTaskId(task.id())) {
                throw new IllegalStateException(
                        "Image generation task is already bound to a studio generation job: " + task.id());
            }
            job.attachGenerationTask(task.id(), now);
            jobRepository.save(job);
            eventService.append(job, "RETRY", now);
            return toView(job);
        });
    }

    private PreparedGeneration prepareDirectRetry(
            long jobId, LocalPrincipal actor, String canonicalModelCode, BigDecimal unitCost) {
        Instant now = clock.instant();
        String traceId = newBillingTraceId();
        return transactions.execute(status -> {
            StudioGenerationJobEntity job = requireLockedJob(jobId);
            authorizeJob(job, actor);
            requireRetryable(job);
            job.prepareDirectRetry(canonicalModelCode, traceId, unitCost, now);
            if (unitCost.signum() > 0) {
                billingService.reserve(
                        job.getOwnerUserId(), job.getId(), traceId, unitCost, BILLING_BIZ_TYPE);
            }
            jobRepository.save(job);
            eventService.append(job, "RETRY", now);
            eventService.append(job, "PROCESSING", now);
            return new PreparedGeneration(job.getId(), job.getInputText());
        });
    }

    private StudioGenerationJobView submitTextJob(
            StudioEpisodeReference episode, NormalizedRequest request) {
        TextModelSpec model = modelCatalogService.requireTextModel(request.modelCode());
        BigDecimal unitCost = money(model.unitCost());
        PreparedGeneration prepared;
        try {
            prepared = prepareDirectJob(episode, request, model.modelCode(), unitCost);
        } catch (DataIntegrityViolationException exception) {
            return replayRacedSubmission(episode, request, exception);
        }
        TextProviderResult result;
        try {
            result = invokeTextProvider(model, request.input());
        } catch (RuntimeException exception) {
            return completeDirectFailure(prepared, exception, "Studio text generation failed.");
        }
        return completeDirectSuccess(
                prepared, result.content(), textResultJson(result.content()), null);
    }

    private StudioGenerationJobView submitImageJob(
            StudioEpisodeReference episode, NormalizedRequest request) {
        ImageModelSpec model = modelCatalogService.requireImageModel(request.modelCode());
        BigDecimal unitCost = money(model.unitCost());
        Instant now = clock.instant();
        String traceId = newBillingTraceId();
        try {
            return transactions.execute(status -> {
                StudioGenerationJobEntity job = new StudioGenerationJobEntity(
                        episode.id(),
                        episode.ownerUserId(),
                        request.stage().name(),
                        request.artifactType().name(),
                        model.modelCode(),
                        request.clientRequestId(),
                        request.input(),
                        request.size(),
                        request.workspaceId(),
                        request.nodeId(),
                        traceId,
                        unitCost,
                        now);
                job.markDelegatedImage(now);
                StudioGenerationJobEntity saved = jobRepository.saveAndFlush(job);
                ImageGenerationView task = imageGenerationService.submit(
                        new SubmitImageGenerationCommand(
                                model.modelCode(),
                                request.input(),
                                request.size(),
                                imageIdempotencyKey(saved.getId(), saved.getAttemptNumber()),
                                request.workspaceId(),
                                request.nodeId()),
                        ownerPrincipal(episode.ownerUserId()));
                if (jobRepository.existsByGenerationTaskId(task.id())) {
                    throw new IllegalStateException(
                            "Image generation task is already bound to a studio generation job: " + task.id());
                }
                saved.attachGenerationTask(task.id(), now);
                jobRepository.save(saved);
                eventService.append(saved, "CREATED", now);
                return toView(saved);
            });
        } catch (DataIntegrityViolationException exception) {
            return replayRacedSubmission(episode, request, exception);
        }
    }

    private StudioGenerationJobView submitGenericJob(
            StudioEpisodeReference episode, NormalizedRequest request) {
        Optional<StudioArtifactGenerator> generator = findGenerator(request.artifactType());
        if (generator.isEmpty()) {
            try {
                return transactions.execute(status -> {
                    Instant now = clock.instant();
                    StudioGenerationJobEntity job = new StudioGenerationJobEntity(
                            episode.id(),
                            episode.ownerUserId(),
                            request.stage().name(),
                            request.artifactType().name(),
                            request.modelCode(),
                            request.clientRequestId(),
                            request.input(),
                            request.size(),
                            request.workspaceId(),
                            request.nodeId(),
                            newBillingTraceId(),
                            ZERO_COST,
                            now);
                    StudioGenerationJobEntity saved = jobRepository.saveAndFlush(job);
                    eventService.append(saved, "CREATED", now);
                    saved.markFailed(
                            UNSUPPORTED_ARTIFACT_TYPE_CODE,
                            UNSUPPORTED_ARTIFACT_TYPE_MESSAGE,
                            ZERO_COST,
                            StudioGenerationBillingStatus.UNBILLED,
                            now);
                    jobRepository.save(saved);
                    eventService.append(saved, "FAILED", now);
                    return toView(saved);
                });
            } catch (DataIntegrityViolationException exception) {
                return replayRacedSubmission(episode, request, exception);
            }
        }
        AvailableModelView model = requireArtifactModel(request.artifactType(), request.modelCode());
        BigDecimal unitCost = money(model.unitCost());
        PreparedGeneration prepared;
        try {
            prepared = prepareDirectJob(episode, request, model.modelCode(), unitCost);
        } catch (DataIntegrityViolationException exception) {
            return replayRacedSubmission(episode, request, exception);
        }
        StudioArtifactResult result;
        try {
            result = generator.get().generate(new StudioArtifactGenerationRequest(
                    prepared.jobId(),
                    episode.id(),
                    episode.ownerUserId(),
                    request.stage(),
                    request.artifactType(),
                    request.input(),
                    request.size(),
                    request.workspaceId(),
                    request.nodeId(),
                    model));
            if (result == null) {
                throw new StudioArtifactGenerationException(
                        "STUDIO_EMPTY_RESULT", "Studio artifact generator returned no result.");
            }
        } catch (RuntimeException exception) {
            return completeDirectFailure(prepared, exception, "Studio artifact generation failed.");
        }
        return completeDirectSuccess(
                prepared, result.resultText(), result.resultJson(), result.resultAssetId());
    }

    private PreparedGeneration prepareDirectJob(
            StudioEpisodeReference episode,
            NormalizedRequest request,
            String canonicalModelCode,
            BigDecimal unitCost) {
        Instant now = clock.instant();
        String traceId = newBillingTraceId();
        return transactions.execute(status -> {
            StudioGenerationJobEntity job = new StudioGenerationJobEntity(
                    episode.id(),
                    episode.ownerUserId(),
                    request.stage().name(),
                    request.artifactType().name(),
                    canonicalModelCode,
                    request.clientRequestId(),
                    request.input(),
                    request.size(),
                    request.workspaceId(),
                    request.nodeId(),
                    traceId,
                    unitCost,
                    now);
            StudioGenerationJobEntity saved = jobRepository.saveAndFlush(job);
            eventService.append(saved, "CREATED", now);
            saved.markProcessing(now);
            jobRepository.save(saved);
            if (unitCost.signum() > 0) {
                billingService.reserve(
                        episode.ownerUserId(), saved.getId(), traceId, unitCost, BILLING_BIZ_TYPE);
            }
            eventService.append(saved, "PROCESSING", now);
            return new PreparedGeneration(saved.getId(), request.input());
        });
    }

    private StudioGenerationJobView completeDirectSuccess(
            PreparedGeneration prepared,
            String resultText,
            String resultJson,
            Long resultAssetId) {
        return transactions.execute(status -> {
            StudioGenerationJobEntity job = requireLockedJob(prepared.jobId());
            if (!StudioGenerationJobStatus.PROCESSING.name().equals(job.getStatus())) {
                return toView(job);
            }
            Instant now = clock.instant();
            BigDecimal actualCost = job.getUnitCost();
            StudioGenerationBillingStatus billingStatus;
            if (actualCost.signum() > 0) {
                billingService.settle(
                        job.getOwnerUserId(),
                        job.getId(),
                        job.getBillingTraceId(),
                        actualCost,
                        actualCost,
                        BILLING_BIZ_TYPE);
                billingStatus = StudioGenerationBillingStatus.SETTLED;
            } else {
                billingStatus = StudioGenerationBillingStatus.UNBILLED;
            }
            job.markSucceeded(
                    resultText, resultJson, resultAssetId, actualCost, billingStatus, now);
            applyGeneratedStage(job);
            jobRepository.save(job);
            eventService.append(job, "SUCCEEDED", now);
            return toView(job);
        });
    }

    private StudioGenerationJobView completeDirectFailure(
            PreparedGeneration prepared, RuntimeException exception, String fallbackMessage) {
        String errorCode = errorCode(exception);
        String errorMessage = safeErrorMessage(exception, fallbackMessage);
        LOG.warn(
                "Studio generation failed jobId={} errorCode={} errorType={}",
                prepared.jobId(),
                errorCode,
                exception.getClass().getSimpleName());
        return transactions.execute(status -> {
            StudioGenerationJobEntity job = requireLockedJob(prepared.jobId());
            if (!StudioGenerationJobStatus.PROCESSING.name().equals(job.getStatus())) {
                return toView(job);
            }
            Instant now = clock.instant();
            StudioGenerationBillingStatus billingStatus;
            if (job.getUnitCost().signum() > 0) {
                billingService.refund(
                        job.getOwnerUserId(),
                        job.getId(),
                        job.getBillingTraceId(),
                        job.getUnitCost(),
                        BILLING_BIZ_TYPE);
                billingStatus = StudioGenerationBillingStatus.REFUNDED;
            } else {
                billingStatus = StudioGenerationBillingStatus.UNBILLED;
            }
            job.markFailed(
                    errorCode, errorMessage, ZERO_COST, billingStatus, now);
            jobRepository.save(job);
            eventService.append(job, "FAILED", now);
            return toView(job);
        });
    }

    private StudioGenerationJobView replayRacedSubmission(
            StudioEpisodeReference episode,
            NormalizedRequest request,
            DataIntegrityViolationException exception) {
        return jobRepository
                .findByOwnerUserIdAndClientRequestId(episode.ownerUserId(), request.clientRequestId())
                .map(existing -> replayOrConflict(existing, episode.id(), request))
                .orElseThrow(() -> exception);
    }

    private StudioGenerationJobView replayOrConflict(
            StudioGenerationJobEntity existing, long episodeId, NormalizedRequest request) {
        if (!matchesRequest(existing, episodeId, request)) {
            throw new ConflictException(
                    "STUDIO_GENERATION_IDEMPOTENCY_CONFLICT",
                    "The clientRequestId was already used with a different studio generation request.");
        }
        return toView(existing);
    }

    private static boolean matchesRequest(
            StudioGenerationJobEntity job, long episodeId, NormalizedRequest request) {
        return job.getEpisodeId() == episodeId
                && job.getStage().equals(request.stage().name())
                && job.getArtifactType().equals(request.artifactType().name())
                && job.getModelCode().equals(request.modelCode())
                && job.getInputText().equals(request.input())
                && Objects.equals(job.getSize(), request.size())
                && Objects.equals(job.getWorkspaceId(), request.workspaceId())
                && Objects.equals(job.getNodeId(), request.nodeId());
    }

    private Optional<StudioArtifactGenerator> findGenerator(StudioArtifactType artifactType) {
        List<StudioArtifactGenerator> matches = artifactGenerators.stream()
                .filter(generator -> generator.artifactType() == artifactType)
                .toList();
        if (matches.size() > 1) {
            throw new IllegalStateException(
                    "Multiple studio artifact generators support artifactType " + artifactType + ".");
        }
        return matches.stream().findFirst();
    }

    private AvailableModelView requireArtifactModel(StudioArtifactType artifactType, String modelCode) {
        int page = 0;
        while (true) {
            PageResult<AvailableModelView> models = modelCatalogService
                    .listAvailableModels(artifactType.name(), page, PageValidator.MAX_PAGE_SIZE);
            Optional<AvailableModelView> match = models.items().stream()
                    .filter(candidate -> candidate.modelCode().equals(modelCode))
                    .findFirst();
            if (match.isPresent()) {
                return match.get();
            }
            page += 1;
            if ((long) page * PageValidator.MAX_PAGE_SIZE >= models.total()) {
                throw new NotFoundException(
                        "MODEL_NOT_FOUND", "Studio artifact model was not found.");
            }
        }
    }

    private TextProviderResult invokeTextProvider(TextModelSpec model, String input) {
        TextProviderClient client = textProviderClients.stream()
                .filter(candidate -> candidate.protocol().equals(model.protocol()))
                .findFirst()
                .orElseThrow(() -> new TextProviderException(
                        "PROVIDER_NOT_FOUND", "No text provider adapter supports this protocol."));
        TextProviderResult result = client.complete(new TextProviderRequest(
                model.providerCode(),
                model.baseUrl(),
                resolveApiKey(model.apiKeyEnv()),
                model.modelCode(),
                List.of(new TextProviderMessage("user", input))));
        if (result == null || !StringUtils.hasText(result.content())) {
            throw new TextProviderException(
                    "PROVIDER_EMPTY_RESULT", "Text provider returned no content.");
        }
        if (result.content().length() > MAX_RESULT_TEXT_LENGTH) {
            throw new TextProviderException(
                    "PROVIDER_RESPONSE_TOO_LONG",
                    "Text provider response exceeds the allowed length.");
        }
        return result;
    }

    private String resolveApiKey(String envName) {
        if (!StringUtils.hasText(envName)) {
            return null;
        }
        return environment.getProperty(envName.trim());
    }

    private String textResultJson(String content) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("text", content);
        return writeJson(result, "Studio text generation result could not be serialized.");
    }

    private String imageResultJson(long assetId, String imageUrl) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("assetId", assetId);
        result.put("imageUrl", imageUrl);
        return writeJson(result, "Studio image generation result could not be serialized.");
    }

    private String writeJson(Map<String, Object> value, String failureMessage) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new IllegalStateException(failureMessage, exception);
        }
    }

    private void applyGeneratedStage(StudioGenerationJobEntity job) {
        if (job.getAppliedStageRevision() != null) {
            return;
        }
        StudioStageView stage = studioService.applyGenerationResult(
                job.getEpisodeId(),
                job.getStage(),
                stageContent(job),
                ownerPrincipal(job.getOwnerUserId()));
        job.recordAppliedStageRevision(stage.revision());
    }

    private String stageContent(StudioGenerationJobEntity job) {
        if (StringUtils.hasText(job.getResultJson())) {
            return job.getResultJson();
        }
        if (job.getResultText() == null && job.getResultAssetId() == null) {
            throw new IllegalStateException(
                    "Studio generation job has no result to write back: " + job.getId());
        }
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("resultText", job.getResultText());
        content.put("resultAssetId", job.getResultAssetId());
        return writeJson(content, "Studio generation stage content could not be serialized.");
    }

    private StudioGenerationJobEntity requireLockedJob(long jobId) {
        return jobRepository.findByIdForUpdate(jobId)
                .orElseThrow(() -> new IllegalStateException(
                        "Studio generation job disappeared: " + jobId));
    }

    private static void authorizeJob(StudioGenerationJobEntity job, LocalPrincipal actor) {
        if (!actor.isMgt() && job.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException(
                    "STUDIO_GENERATION_JOB_ACCESS_DENIED",
                    "You do not have access to this studio generation job.");
        }
    }

    private static void requireRetryable(StudioGenerationJobEntity job) {
        requireRetryableStatus(job.getStatus());
    }

    private static void requireRetryableStatus(String status) {
        if (!StudioGenerationJobStatus.FAILED.name().equals(status)
                && !StudioGenerationJobStatus.CANCELLED.name().equals(status)) {
            throw new ConflictException(NOT_RETRYABLE_ERROR_CODE, NOT_RETRYABLE_ERROR_MESSAGE);
        }
    }

    private static String imageIdempotencyKey(long jobId, int attemptNumber) {
        return attemptNumber == 1
                ? "studio-generation-job-" + jobId
                : "studio-generation-job-" + jobId + "-attempt-" + attemptNumber;
    }

    private static boolean isTerminal(String status) {
        return StudioGenerationJobStatus.isTerminal(status);
    }

    private StudioGenerationJobView toView(StudioGenerationJobEntity job) {
        return new StudioGenerationJobView(
                job.getId(),
                job.getEpisodeId(),
                job.getStage(),
                job.getArtifactType(),
                job.getModelCode(),
                job.getClientRequestId(),
                job.getInputText(),
                job.getSize(),
                job.getWorkspaceId(),
                job.getNodeId(),
                job.getStatus(),
                job.getBillingStatus(),
                job.getAttemptNumber(),
                job.getAppliedStageRevision(),
                job.getUnitCost(),
                job.getActualCost(),
                job.getGenerationTaskId(),
                job.getResultAssetId(),
                job.getResultText(),
                job.getResultJson(),
                job.getErrorCode(),
                job.getErrorMessage(),
                job.getCreatedAt(),
                job.getUpdatedAt(),
                job.getCompletedAt());
    }

    private static NormalizedRequest normalize(StudioGenerationJobCommand command) {
        StudioStage stage = StudioStage.parse(command.stage());
        StudioArtifactType artifactType = StudioArtifactType.parse(command.artifactType());
        String modelCode = command.modelCode().trim();
        String size = command.size() == null ? null : command.size().trim();
        Long workspaceId = command.workspaceId();
        String nodeId = command.nodeId() == null ? null : command.nodeId().trim();
        if ((workspaceId == null) != (nodeId == null)) {
            throw new ValidationException(
                    "INVALID_GENERATION_TARGET",
                    "workspaceId and nodeId must be provided together.");
        }
        if (nodeId != null && nodeId.isBlank()) {
            throw new ValidationException("INVALID_NODE_ID", "nodeId must not be blank.");
        }
        return new NormalizedRequest(
                stage,
                artifactType,
                modelCode,
                command.input(),
                size,
                workspaceId,
                nodeId,
                command.clientRequestId().trim());
    }

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(4, RoundingMode.HALF_UP);
    }

    private static String newBillingTraceId() {
        return "studio_" + UUID.randomUUID().toString().replace("-", "");
    }

    private static LocalPrincipal ownerPrincipal(long ownerUserId) {
        return new LocalPrincipal(
                ownerUserId,
                "studio-generation",
                "studio-generation-" + ownerUserId,
                null,
                null,
                Set.of("USER"),
                Set.of());
    }

    private static String errorCode(RuntimeException exception) {
        if (exception instanceof StudioArtifactGenerationException generationException) {
            return generationException.code();
        }
        if (exception instanceof TextProviderException providerException) {
            return providerException.code();
        }
        if (exception instanceof DomainException domainException) {
            return domainException.code();
        }
        return "STUDIO_GENERATION_FAILED";
    }

    private static String safeErrorMessage(RuntimeException exception, String fallbackMessage) {
        if (exception instanceof StudioArtifactGenerationException
                || exception instanceof TextProviderException
                || exception instanceof DomainException) {
            String message = exception.getMessage();
            if (StringUtils.hasText(message)) {
                String trimmed = message.trim();
                return trimmed.length() > MAX_ERROR_MESSAGE_LENGTH
                        ? trimmed.substring(0, MAX_ERROR_MESSAGE_LENGTH)
                        : trimmed;
            }
        }
        return fallbackMessage;
    }

    private static NotFoundException jobNotFound() {
        return new NotFoundException(
                "STUDIO_GENERATION_JOB_NOT_FOUND", "Studio generation job was not found.");
    }

    private static void validatePage(int page, int size) {
        PageValidator.validate(page, size);
    }

    private record NormalizedRequest(
            StudioStage stage,
            StudioArtifactType artifactType,
            String modelCode,
            String input,
            String size,
            Long workspaceId,
            String nodeId,
            String clientRequestId) {
    }

    private record PreparedGeneration(long jobId, String input) {
    }
}
