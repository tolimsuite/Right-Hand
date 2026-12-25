package cn.tolim.righthand.application.core.canvas.service.impl;

import cn.tolim.righthand.application.core.billing.dto.BillingCalcResult;
import cn.tolim.righthand.application.core.billing.service.BillingPreHoldCalculationService;
import cn.tolim.righthand.application.core.billing.service.BillingQuoteAssembler;
import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.CanvasObject;
import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.CanvasResource;
import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.NodeResultSelection;
import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.Operation;
import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.OperationObject;
import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.TaskBinding;
import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.Workspace;
import cn.tolim.righthand.application.core.canvas.dto.CanvasRequests;
import cn.tolim.righthand.application.core.canvas.mapper.CanvasMapper;
import cn.tolim.righthand.application.core.canvas.service.CanvasAccessService;
import cn.tolim.righthand.application.core.canvas.service.CanvasCollaborationService;
import cn.tolim.righthand.application.core.canvas.service.CanvasGenerationService;
import cn.tolim.righthand.application.core.canvas.service.CanvasImageEditTaskGuard;
import cn.tolim.righthand.application.core.canvas.service.CanvasPlainText;
import cn.tolim.righthand.application.core.canvas.service.CanvasProjectService;
import cn.tolim.righthand.application.core.canvas.service.CanvasResourceService;
import cn.tolim.righthand.application.core.common.error.TaskErrorResult;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.generation.dto.GenerationRequests;
import cn.tolim.righthand.application.core.generation.service.GenerationTargetBindingService;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTaskResponse;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.PreparedMediaBillingInput;
import cn.tolim.righthand.application.core.media.dto.ReferenceAudioInput;
import cn.tolim.righthand.application.core.media.eta.MediaEtaService;
import cn.tolim.righthand.application.core.media.event.MediaTaskCompletedEvent;
import cn.tolim.righthand.application.core.media.event.MediaTaskOssPersistedEvent;
import cn.tolim.righthand.application.core.media.event.MediaTaskProgressEvent;
import cn.tolim.righthand.application.core.media.service.CanvasMediaTaskCancelPolicy;
import cn.tolim.righthand.application.core.media.service.IMediaGenerationService;
import cn.tolim.righthand.application.core.media.service.MediaBillingQuotePreparer;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunStepMapper;
import cn.tolim.righthand.communal.integration.json.JsonSafeId;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
@Slf4j
public class CanvasGenerationServiceImpl implements CanvasGenerationService, GenerationTargetBindingService {
    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.beans.factory.ObjectProvider<
                    cn.tolim.righthand.application.core.runtime.service.RuntimeToolRegistry>
            toolRegistries;

    private static final Set<String> TERMINAL = Set.of("SUCCEEDED", "FAILED", "CANCELLED");
    private static final Set<String> RESOURCE_MEDIA_TYPES = Set.of("IMAGE", "VIDEO", "AUDIO");
    private static final Set<String> AUDIO_TRACK_OUTPUT_CAPABILITIES =
            Set.of("voice_only", "background_only", "voice_background");
    private static final long SUBMIT_INTENT_TIMEOUT_MILLIS = TimeUnit.MINUTES.toMillis(2);
    private final cn.tolim.righthand.application.core.media.provider.audio.OfficialAudioAttachmentService
            audioAttachments;
    private final CanvasMapper canvasMapper;
    private final RightHandMediaTaskMapper mediaTaskMapper;
    private final IMediaGenerationService mediaGenerationService;
    private final MediaEtaService mediaEtaService;
    private final cn.tolim.righthand.application.core.media.service.MediaConcurrencyLimiter mediaConcurrencyLimiter;
    private final CanvasAccessService accessService;
    private final CanvasCollaborationService collaborationService;
    private final CanvasResourceService resourceService;
    private final CanvasProjectService projectService;
    private final RightHandRuntimeRunMapper runtimeRunMapper;
    private final RightHandRuntimeRunStepMapper runtimeRunStepMapper;
    private final PlatformTransactionManager transactionManager;
    private final RedissonClient redissonClient;
    private final MediaUrlResolver mediaUrlResolver;
    private final MediaBillingQuotePreparer mediaBillingQuotePreparer;
    private final BillingPreHoldCalculationService billingPreHoldCalculationService;
    private final BillingQuoteAssembler billingQuoteAssembler;
    private final cn.tolim.righthand.application.core.runtime.assistant.admission.RuntimeOperationSubmissionGuard
            assistantSubmissionGuard;

    @Override
    public Map<String, Object> prepareAudioAttachment(CanvasRequests.AudioAttachment input, Long userId) {
        var workspace = accessService.requireWorkspace(input.getWorkspaceId(), userId, "OWNER", "EDITOR");
        accessService.requireFeature(userId, workspace.getProjectId(), "canvas.generate");
        var owned = resourceService.requireResources(workspace.getId(), List.of(input.getResourceId()), userId);
        String id = audioAttachments.prepare(
                input.getModelCode(),
                input.getCapabilityCode(),
                "canvas.audio.generate",
                input.getField(),
                mediaUrlResolver.toFullUrl(owned.get(0).getStorageUrl()),
                userId);
        return Map.of("referenceId", id, "resourceId", input.getResourceId().toString());
    }

    @Override
    public BillingQuoteVO quoteAudio(CanvasRequests.AudioQuote input, Long userId) {
        Workspace workspace = accessService.requireWorkspace(input.getWorkspaceId(), userId, "OWNER", "EDITOR");
        accessService.requireFeature(userId, workspace.getProjectId(), "canvas.generate");
        var resources = resourceService.requireResources(workspace.getId(), input.getResourceIds(), userId);
        var request = audioRequest(
                input.getRequest(),
                audioFunction(input.getFuncCode()),
                workspace,
                userId,
                "canvas:audio:quote:" + workspace.getId(),
                resources);
        return audioPrice(request);
    }

    @Override
    public MediaTaskResponse generateAudio(CanvasRequests.GenerateAudio input, Long userId) {
        Workspace workspace = accessService.requireWorkspace(input.getWorkspaceId(), userId, "OWNER", "EDITOR");
        accessService.requireFeature(userId, workspace.getProjectId(), "canvas.generate");
        NodeSubmission node = new NodeSubmission(
                input.getObjectId(),
                input.getExpectedVersion(),
                input.getSessionId(),
                input.getLockToken(),
                input.getOperationId(),
                null);
        return withSubmissionLock(workspace.getId(), node.operationId(), () -> {
            String callId = "canvas:" + workspace.getId() + ":" + input.getOperationId();
            String digest = requestHash(input, input.getRequest(), "AUDIO", userId);
            var existing = canvasMapper.selectTaskBindingByOperation(workspace.getId(), node.operationId());
            if (existing != null) {
                CanvasObject originalIdentity = new CanvasObject();
                originalIdentity.setObjectId(node.objectId());
                originalIdentity.setObjectVersion(node.expectedVersion());
                validateDuplicate(existing, originalIdentity, userId, "AUDIO", digest);
                if (existing.getTaskId() != null) return visibleTask(existing, userId);
                var recovered = recoverSubmittedTask(existing, callId, userId);
                if (recovered != null) return recovered;
            }
            var target = requireNode(workspace.getId(), node.objectId(), node.expectedVersion());
            String function = audioFunction(input.getFuncCode());
            var content = JSON.parseObject(target.getContentJson());
            if ("canvas.video.soundtrack".equals(function)) {
                if (!"VIDEO".equalsIgnoreCase(content.getString("nodeType")))
                    throw new ServiceException(Messages.get(
                            "error.application_core.canvas.service.impl.canvas_generation_service_impl.1"));
            } else if (!isAudioNode(content)) {
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.2"));
            }
            var resources = resourceService.requireResources(workspace.getId(), input.getResourceIds(), userId);
            var request = audioRequest(input.getRequest(), function, workspace, userId, callId, resources);
            audioPrice(request);
            return submitPreparedGeneration(
                    node,
                    workspace,
                    userId,
                    "AUDIO",
                    digest,
                    callId,
                    () -> mediaGenerationService.generateAudio(request));
        });
    }

    private BillingQuoteVO audioPrice(cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest request) {
        PreparedMediaBillingInput prepared = mediaBillingQuotePreparer.prepareTrustedAudioBilling(request);
        BillingCalcResult price =
                billingPreHoldCalculationService.calculate(prepared.modelConfig(), prepared.billingInput());
        if (price == null || !price.isMatched())
            throw new ServiceException(
                    price == null
                            ? Messages.get("error.application_core.billing.service.impl.billing_facade_service_impl.4")
                            : price.getErrorMessage());
        return billingQuoteAssembler.single("MEDIA_AUDIO", prepared.modelConfig(), price, 1);
    }

    private cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest audioRequest(
            cn.tolim.righthand.application.core.media.dto.OfficialAudioGenerateRequest input,
            String function,
            Workspace workspace,
            Long userId,
            String callId,
            List<CanvasResource> resources) {
        var request = input.toInternal(userId);
        request.setBusinessFuncCode(function);
        if ("canvas.video.soundtrack".equals(function)) {
            Object includes = request.getOptions().get("include");
            var outputs = new java.util.LinkedHashSet<>();
            if (includes instanceof List<?> list) outputs.addAll(list);
            outputs.add("video_url");
            request.getOptions().put("include", List.copyOf(outputs));
        }
        request.setProjectId(workspace.getProjectId());
        request.setEpisodeId(0L);
        request.setBizTaskType("canvas_node");
        request.setCallId(callId);
        request.setCallIdentity("canvas-audio");
        request.setOfficialIdempotencyKey(callId);
        Set<String> allowedUrls = resources.stream()
                .map(CanvasResource::getStorageUrl)
                .map(mediaUrlResolver::toFullUrl)
                .collect(java.util.stream.Collectors.toSet());
        validateAudioResourceUrls(request.getOptions(), "", allowedUrls);
        return request;
    }

    private static String audioFunction(String requested) {
        if (requested == null || requested.isBlank()) return "canvas.audio.generate";
        if (Set.of("canvas.audio.generate", "canvas.audio.separation", "canvas.video.soundtrack")
                .contains(requested)) return requested;
        throw new ServiceException(
                Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.3"));
    }

    private void validateAudioResourceUrls(Object value, String key, Set<String> allowed) {
        if (value instanceof Map<?, ?> map) {
            for (var entry : map.entrySet())
                validateAudioResourceUrls(entry.getValue(), String.valueOf(entry.getKey()), allowed);
        } else if (value instanceof List<?> list) {
            for (Object item : list) validateAudioResourceUrls(item, key, allowed);
        } else if (value instanceof String text
                && key.equals("reference_audio")
                && (text.startsWith("file://") || text.startsWith("speaker://"))) {
        } else if (value instanceof String text
                && (key.endsWith("url")
                        || Set.of(
                                        "video",
                                        "videos",
                                        "file",
                                        "reference_audio",
                                        "reference_image",
                                        "source_audio",
                                        "custom_subtitle")
                                .contains(key))) {
            if (!allowed.contains(text))
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.4"));
        } else if (key.endsWith("_base64") || key.endsWith("_data")) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.5"));
        }
    }

    @Override
    public MediaTaskResponse generateImage(CanvasRequests.GenerateImage request, Long userId) {
        return generate(request, request.getRequest(), null, userId, "IMAGE");
    }

    @Override
    public MediaTaskResponse generateVideo(CanvasRequests.GenerateVideo request, Long userId) {
        return generate(request, null, request.getRequest(), userId, "VIDEO");
    }

    @Override
    public BillingQuoteVO quoteVideoTool(CanvasRequests.VideoToolQuote input, Long userId) {
        Workspace workspace = accessService.requireWorkspace(input.getWorkspaceId(), userId, "OWNER", "EDITOR");
        accessService.requireFeature(userId, workspace.getProjectId(), "canvas.generate");
        List<CanvasResource> resources =
                resourceService.requireResources(workspace.getId(), input.getResourceIds(), userId);
        MediaVideoGenerateRequest request = input.getRequest();
        prepareVideoToolCapability(input.getVideoTool(), request);
        sanitize(request, workspace, userId, "canvas:quote:" + workspace.getId(), resources);
        applyVideoTool(input.getVideoTool(), request, workspace.getId(), resources);
        PreparedMediaBillingInput prepared = mediaBillingQuotePreparer.prepareVideoBilling(request);
        BillingCalcResult price =
                billingPreHoldCalculationService.calculate(prepared.modelConfig(), prepared.billingInput());
        if (price == null || !price.isMatched()) {
            throw new ServiceException(
                    price == null
                            ? Messages.get("error.application_core.billing.service.impl.billing_facade_service_impl.4")
                            : price.getErrorMessage());
        }
        return billingQuoteAssembler.single("MEDIA_VIDEO", prepared.modelConfig(), price, 1);
    }

    @Override
    public MediaTaskResponse submitNode(
            GenerationRequests.Base request,
            Long userId,
            String mediaType,
            String requestHash,
            String callId,
            Supplier<MediaTaskResponse> submitter) {
        NodeSubmission node = nodeSubmission(request);
        Workspace workspace = accessService.requireWorkspace(request.getWorkspaceId(), userId, "OWNER", "EDITOR");
        return withSubmissionLock(
                workspace.getId(),
                node.operationId(),
                () -> submitPreparedGeneration(node, workspace, userId, mediaType, requestHash, callId, submitter));
    }

    @Override
    public MediaTaskResponse streamNode(
            GenerationRequests.Base request,
            Long userId,
            String mediaType,
            String requestHash,
            String callId,
            GenerationTargetBindingService.StreamStarter streamStarter) {
        NodeSubmission node = nodeSubmission(request);
        Workspace workspace = accessService.requireWorkspace(request.getWorkspaceId(), userId, "OWNER", "EDITOR");
        RLock submitLock = acquireSubmissionLock(workspace.getId(), node.operationId());
        try {
            PreparedSubmission prepared = prepareSubmission(node, workspace, userId, mediaType, requestHash, callId);
            if (prepared.existingTask() != null) return prepared.existingTask();
            AtomicBoolean bound = new AtomicBoolean(false);
            try {
                streamStarter.start(task -> {
                    bindSubmittedResponse(prepared.binding(), task, userId);
                    bound.set(true);
                    unlockSubmissionLock(submitLock);
                });
                if (!bound.get()) {
                    throw new ServiceException(Messages.get(
                            "error.application_core.canvas.service.impl.canvas_generation_service_impl.6"));
                }
                return null;
            } catch (RuntimeException failure) {
                if (bound.get()) throw failure;
                MediaTaskResponse recovered = recoverSubmittedTask(prepared.binding(), callId, userId);
                if (recovered != null) return recovered;
                failTaskIntent(prepared.binding());
                throw failure;
            }
        } finally {
            unlockSubmissionLock(submitLock);
        }
    }

    private MediaTaskResponse generate(
            CanvasRequests.GenerationBase base,
            MediaImageGenerateRequest image,
            MediaVideoGenerateRequest video,
            Long userId,
            String mediaType) {
        Workspace workspace = accessService.requireWorkspace(base.getWorkspaceId(), userId, "OWNER", "EDITOR");
        NodeSubmission node = new NodeSubmission(
                base.getObjectId(),
                base.getExpectedVersion(),
                base.getSessionId(),
                base.getLockToken(),
                base.getOperationId(),
                null);
        return withSubmissionLock(workspace.getId(), node.operationId(), () -> {
            List<CanvasResource> resources =
                    resourceService.requireResources(workspace.getId(), base.getResourceIds(), userId);
            String callId = "canvas:" + workspace.getId() + ":" + base.getOperationId();
            String requestHash = requestHash(base, image == null ? video : image, mediaType, userId);
            if (image != null) sanitize(image, workspace, userId, callId, resources);
            else {
                if (base instanceof CanvasRequests.GenerateVideo videoRequest && videoRequest.getVideoTool() != null) {
                    prepareVideoToolCapability(videoRequest.getVideoTool(), video);
                }
                sanitize(video, workspace, userId, callId, resources);
                if (base instanceof CanvasRequests.GenerateVideo videoRequest && videoRequest.getVideoTool() != null) {
                    applyVideoTool(videoRequest.getVideoTool(), video, workspace.getId(), resources);
                }
            }
            return submitPreparedGeneration(
                    node,
                    workspace,
                    userId,
                    mediaType,
                    requestHash,
                    callId,
                    () -> image != null
                            ? mediaGenerationService.submitImage(image)
                            : mediaGenerationService.submitVideo(video));
        });
    }

    @Override
    public void prepareAssistantImageReferences(
            Long workspaceId, Long userId, String callId, List<Long> resourceIds, MediaImageGenerateRequest request) {
        Workspace workspace = accessService.requireWorkspace(workspaceId, userId, "OWNER", "EDITOR");
        accessService.requireFeature(userId, workspace.getProjectId(), "canvas.generate");
        sanitize(
                request, workspace, userId, callId, resourceService.requireResources(workspaceId, resourceIds, userId));
    }

    @Override
    public void prepareAssistantVideoReferences(
            Long workspaceId, Long userId, String callId, List<Long> resourceIds, MediaVideoGenerateRequest request) {
        Workspace workspace = accessService.requireWorkspace(workspaceId, userId, "OWNER", "EDITOR");
        accessService.requireFeature(userId, workspace.getProjectId(), "canvas.generate");
        sanitize(
                request, workspace, userId, callId, resourceService.requireResources(workspaceId, resourceIds, userId));
    }

    @Override
    public void prepareAssistantVideoReferences(
            Long workspaceId,
            Long userId,
            String callId,
            List<Long> resourceIds,
            Map<Long, String> roles,
            MediaVideoGenerateRequest request) {
        if (roles == null || roles.isEmpty()) {
            prepareAssistantVideoReferences(workspaceId, userId, callId, resourceIds, request);
            return;
        }
        if (resourceIds == null
                || !new java.util.HashSet<>(resourceIds).containsAll(roles.keySet())
                || roles.values().stream()
                        .anyMatch(role -> role == null
                                || !Set.of("REFERENCE", "FIRST_FRAME", "LAST_FRAME")
                                        .contains(role)))
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.7"));
        Workspace workspace = accessService.requireWorkspace(workspaceId, userId, "OWNER", "EDITOR");
        accessService.requireFeature(userId, workspace.getProjectId(), "canvas.generate");
        List<CanvasResource> resources = resourceService.requireResources(workspaceId, resourceIds, userId);
        if (resources.stream()
                .anyMatch(resource -> resource.getMediaType() == null
                        || !Set.of("IMAGE", "VIDEO", "AUDIO").contains(resource.getMediaType())))
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.8"));
        sanitize(request, workspace, userId, callId, List.of());
        var resolved = resources.stream()
                .map(
                        resource -> new cn.tolim.righthand.application.core.generation.service
                                .GenerationResourceResolver.ResolvedResource(
                                resource.getId(),
                                "canvas-resource-" + resource.getId(),
                                roles.getOrDefault(resource.getId(), "REFERENCE"),
                                resource.getMediaType(),
                                mediaUrlResolver.toFullUrl(resource.getStorageUrl()),
                                resource.getFileSize(),
                                resource.getMimeType(),
                                resource.getMetadataJson(),
                                null))
                .toList();
        Map<String, Object> options =
                new java.util.LinkedHashMap<>(request.getOptions() == null ? Map.of() : request.getOptions());
        cn.tolim.righthand.application.core.generation.service.GenerationVideoReferences.apply(
                request, resolved, options, mediaUrlResolver);
    }

    @Override
    public MediaTaskResponse submitAssistantMedia(
            cn.tolim.righthand.application.core.canvas.runtime.RuntimeScopeAccess.Scope target,
            cn.tolim.righthand.application.core.runtime.assistant.admission.RuntimeOperationSubmissionClaim claim,
            String mediaType,
            String requestHash,
            Supplier<MediaTaskResponse> submitter) {
        if (target == null
                || claim == null
                || submitter == null
                || !Objects.equals(target.runId(), claim.getRunId())
                || !Objects.equals(target.userId(), claim.getUserId())
                || !Set.of("IMAGE", "VIDEO", "AUDIO").contains(mediaType)
                || requestHash == null
                || !requestHash.matches("[a-f0-9]{64}")) {
            throw new ServiceException("CANVAS_ASSISTANT_MEDIA_IDENTITY_INVALID");
        }
        String operationId = assistantMediaOperationId(claim.getRunId(), claim.getIdempotencyKey());
        String callId = claim.getIdempotencyKey();
        Workspace workspace = accessService.requireWorkspace(target.workspaceId(), target.userId(), "OWNER", "EDITOR");
        if (!Objects.equals(workspace.getProjectId(), target.projectId())) {
            throw new ServiceException("CANVAS_ASSISTANT_MEDIA_PROJECT_CHANGED");
        }
        return withSubmissionLock(workspace.getId(), operationId, () -> {
            TaskBinding intent = tx().execute(status -> {
                var decision = assistantSubmissionGuard.assertBeforeTaskBinding(claim);
                accessService.requireFeature(target.userId(), target.projectId(), "canvas.generate");
                CanvasObject node = requireNode(target.workspaceId(), target.objectId(), target.objectVersion());
                var existing = canvasMapper.selectTaskBindingByOperation(target.workspaceId(), operationId);
                if (existing != null) {
                    validateDuplicate(existing, node, target.userId(), mediaType, requestHash);
                    if (!Objects.equals(existing.getCallId(), callId)) {
                        throw new ServiceException("CANVAS_ASSISTANT_MEDIA_CALL_CHANGED");
                    }
                    return existing;
                }
                if (decision
                        != cn.tolim.righthand.application.core.runtime.assistant.admission
                                .RuntimeOperationSubmissionDecision.PROCEED_NEW_CLAIM) {
                    throw new ServiceException("CANVAS_ASSISTANT_MEDIA_RECEIPT_PENDING");
                }
                canvasMapper.lockProjectMemberQuota(target.projectId());
                long fence = collaborationService.requireAssistantRuntimeFence(
                        target.workspaceId(),
                        target.objectId(),
                        target.objectVersion(),
                        target.userId(),
                        target.runId(),
                        target.runtimeFencingToken());
                if (!Objects.equals(fence, target.nodeFence())) {
                    throw new ServiceException("CANVAS_ASSISTANT_MEDIA_FENCE_CHANGED");
                }
                return createIntent(
                        workspace, node, operationId, requestHash, callId, target.userId(), mediaType, null, fence);
            });
            if (intent == null) throw new ServiceException("CANVAS_ASSISTANT_MEDIA_INTENT_MISSING");
            if (intent.getTaskId() != null) return visibleTask(intent, target.userId());
            MediaTaskResponse recovered = recoverSubmittedTask(intent, callId, target.userId());
            if (recovered != null) return recovered;
            if (TERMINAL.contains(intent.getStatus())) {
                throw new ServiceException("CANVAS_ASSISTANT_MEDIA_INTENT_TERMINAL");
            }
            try {
                collaborationService.beginAssistantTaskLock(
                        target.workspaceId(),
                        target.objectId(),
                        target.objectVersion(),
                        target.userId(),
                        target.runId(),
                        target.runtimeFencingToken(),
                        target.nodeFence(),
                        operationId,
                        callId);
                return bindSubmittedResponse(intent, submitter.get(), target.userId());
            } catch (RuntimeException failure) {
                recovered = recoverSubmittedTask(intent, callId, target.userId());
                if (recovered != null) return recovered;
                failTaskIntent(intent);
                throw failure;
            }
        });
    }

    public static String assistantMediaOperationId(Long runId, String callId) {
        if (runId == null || runId < 1 || callId == null || callId.isBlank() || callId.length() > 100) {
            throw new ServiceException("CANVAS_ASSISTANT_MEDIA_IDENTITY_INVALID");
        }
        return "asst_media_" + runId + "_" + sha256(callId).substring(0, 32);
    }

    private MediaTaskResponse submitPreparedGeneration(
            NodeSubmission node,
            Workspace workspace,
            Long userId,
            String mediaType,
            String requestHash,
            String callId,
            Supplier<MediaTaskResponse> submitter) {
        PreparedSubmission prepared = prepareSubmission(node, workspace, userId, mediaType, requestHash, callId);
        if (prepared.existingTask() != null) return prepared.existingTask();
        try {
            return bindSubmittedResponse(prepared.binding(), submitter.get(), userId);
        } catch (RuntimeException failure) {
            MediaTaskResponse recovered = recoverSubmittedTask(prepared.binding(), callId, userId);
            if (recovered != null) return recovered;
            failTaskIntent(prepared.binding());
            throw failure;
        }
    }

    private PreparedSubmission prepareSubmission(
            NodeSubmission node,
            Workspace workspace,
            Long userId,
            String mediaType,
            String requestHash,
            String callId) {
        accessService.requireFeature(userId, workspace.getProjectId(), "canvas.generate");
        CanvasObject object = requireNode(workspace.getId(), node.objectId(), node.expectedVersion());
        TaskBinding intent = canvasMapper.selectTaskBindingByOperation(workspace.getId(), node.operationId());
        if (intent != null) {
            validateDuplicate(intent, object, userId, mediaType, requestHash);
            if (intent.getTaskId() != null) return new PreparedSubmission(intent, visibleTask(intent, userId));
            if (TERMINAL.contains(intent.getStatus())) {
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.9"));
            }
            MediaTaskResponse recovered = recoverSubmittedTask(intent, callId, userId);
            if (recovered != null) return new PreparedSubmission(intent, recovered);
            return new PreparedSubmission(intent, null);
        }

        long editFence = collaborationService.requireEditFence(
                workspace.getId(), object.getObjectId(), node.sessionId(), node.lockToken(), userId);
        collaborationService.beginTaskLock(
                workspace.getId(),
                object.getObjectId(),
                node.sessionId(),
                node.lockToken(),
                userId,
                node.operationId());
        try {
            intent = createIntent(
                    workspace,
                    object,
                    node.operationId(),
                    requestHash,
                    callId,
                    userId,
                    mediaType,
                    node.resultFormat(),
                    editFence);
        } catch (RuntimeException failure) {
            collaborationService.releasePendingTaskLock(
                    workspace.getId(), object.getObjectId(), userId, node.operationId());
            throw failure;
        }
        validateDuplicate(intent, object, userId, mediaType, requestHash);
        if (intent.getTaskId() != null) return new PreparedSubmission(intent, visibleTask(intent, userId));
        return new PreparedSubmission(intent, null);
    }

    private MediaTaskResponse bindSubmittedResponse(TaskBinding intent, MediaTaskResponse response, Long userId) {
        if (response == null || response.getTaskId() == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.10"));
        }
        TaskBinding bound = bindResponse(intent, response);
        collaborationService.bindTaskLock(
                bound.getWorkspaceId(), bound.getObjectId(), userId, bound.getOperationId(), bound.getTaskId());
        settleTask(response.getTaskId());
        return withCanvasIdentity(response, bound, userId);
    }

    private MediaTaskResponse recoverSubmittedTask(TaskBinding intent, String callId, Long userId) {
        RightHandMediaTask recovered = findTask(callId);
        return recovered == null ? null : bindSubmittedTask(intent, recovered, userId);
    }

    private <T> T withSubmissionLock(Long workspaceId, String operationId, Supplier<T> action) {
        RLock submitLock = acquireSubmissionLock(workspaceId, operationId);
        try {
            return action.get();
        } finally {
            unlockSubmissionLock(submitLock);
        }
    }

    private RLock acquireSubmissionLock(Long workspaceId, String operationId) {
        RLock submitLock = redissonClient.getLock(submitLockName(workspaceId, operationId));
        boolean locked;
        try {
            locked = submitLock.tryLock(10, TimeUnit.SECONDS);
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.11"));
        }
        if (!locked)
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.12"));
        return submitLock;
    }

    private static void unlockSubmissionLock(RLock submitLock) {
        if (submitLock != null && submitLock.isHeldByCurrentThread()) submitLock.unlock();
    }

    private static NodeSubmission nodeSubmission(GenerationRequests.Base request) {
        GenerationRequests.CanvasNode node = request.getCanvasNode();
        if (node == null || request.getWorkspaceId() == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.13"));
        }
        return new NodeSubmission(
                node.getObjectId(),
                node.getExpectedVersion(),
                node.getEditSessionId(),
                node.getLockToken(),
                request.getClientRequestId(),
                request instanceof GenerationRequests.Text text ? text.getResultFormat() : null);
    }

    private record NodeSubmission(
            String objectId,
            Long expectedVersion,
            String sessionId,
            String lockToken,
            String operationId,
            String resultFormat) {}

    private record PreparedSubmission(TaskBinding binding, MediaTaskResponse existingTask) {}

    private TaskBinding createIntent(
            Workspace workspace,
            CanvasObject object,
            String operationId,
            String requestHash,
            String callId,
            Long userId,
            String mediaType,
            String resultFormat,
            long editFence) {
        return tx().execute(status -> {
            canvasMapper.lockProjectMemberQuota(workspace.getProjectId());
            if (canvasMapper.selectCanvasProject(workspace.getProjectId()) == null)
                throw new ServiceException(Messages.get(
                        "error.application_core.canvas.service.impl.canvas_collaboration_service_impl.28"));
            Long issuedFence = canvasMapper.selectObjectFenceForUpdate(workspace.getId(), object.getObjectId());
            if (!Objects.equals(issuedFence, editFence))
                throw new ServiceException(Messages.get(
                        "error.application_core.canvas.service.impl.canvas_collaboration_service_impl.17"));
            TaskBinding duplicate = canvasMapper.selectTaskBindingByOperation(workspace.getId(), operationId);
            if (duplicate != null) return duplicate;
            CanvasObject current = canvasMapper.selectCanvasObjectForUpdate(workspace.getId(), object.getObjectId());
            if (current == null || current.getDeleted() == 1 || !"NODE".equals(current.getObjectType())) {
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.14"));
            }
            if (!Objects.equals(current.getObjectVersion(), object.getObjectVersion())) {
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.15"));
            }
            TaskBinding binding = new TaskBinding();
            binding.setProjectId(workspace.getProjectId());
            binding.setWorkspaceId(workspace.getId());
            binding.setObjectId(current.getObjectId());
            binding.setInputObjectVersion(current.getObjectVersion());
            binding.setActorUserId(userId);
            binding.setMediaType(mediaType);
            binding.setResultFormat(resultFormat);
            binding.setOperationId(operationId);
            binding.setRequestHash(requestHash);
            binding.setStatus("SUBMITTING");
            binding.setCallId(callId);
            canvasMapper.insertTaskBinding(binding);
            return binding;
        });
    }

    private TaskBinding bindResponse(TaskBinding intent, MediaTaskResponse response) {
        return tx().execute(status -> {
            String storedStatus = TERMINAL.contains(response.getStatus())
                    ? "PROCESSING"
                    : normalizeActiveStatus(response.getStatus());
            if (canvasMapper.bindMediaTask(intent.getId(), response.getTaskId(), storedStatus) != 1) {
                TaskBinding current =
                        canvasMapper.selectTaskBindingByOperation(intent.getWorkspaceId(), intent.getOperationId());
                if (current == null || !Objects.equals(current.getTaskId(), response.getTaskId())) {
                    throw new ServiceException(Messages.get(
                            "error.application_core.canvas.service.impl.canvas_generation_service_impl.16"));
                }
                return current;
            }
            TaskBinding bound = canvasMapper.selectTaskBinding(response.getTaskId());
            persistTaskEventTx(bound, response, "TASK_ACCEPTED");
            return bound;
        });
    }

    private MediaTaskResponse bindSubmittedTask(TaskBinding intent, RightHandMediaTask task, Long userId) {
        if (!Objects.equals(intent.getActorUserId(), task.getUserId())
                || !Objects.equals(intent.getProjectId(), task.getProjectId())) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.17"));
        }
        MediaTaskResponse response = mediaGenerationService.queryTaskLocal(task.getId());
        TaskBinding bound = bindResponse(intent, response);
        collaborationService.bindTaskLock(
                bound.getWorkspaceId(), bound.getObjectId(), userId, bound.getOperationId(), bound.getTaskId());
        settleTask(task.getId());
        return withCanvasIdentity(response, bound, userId);
    }

    @Override
    public MediaTaskResponse taskDetail(Long workspaceId, Long taskId, Long userId) {
        accessService.requireWorkspace(workspaceId, userId, "OWNER", "EDITOR", "VIEWER");
        TaskBinding binding = canvasMapper.selectTaskBinding(taskId);
        if (binding == null || !Objects.equals(binding.getWorkspaceId(), workspaceId))
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.18"));
        settleTask(taskId);
        return visibleTask(binding, userId);
    }

    @Override
    public MediaTaskResponse visibleNodeTask(Long workspaceId, Long taskId, Long userId) {
        return taskDetail(workspaceId, taskId, userId);
    }

    @Override
    public Map<String, Object> activeTasks(Long workspaceId, Long userId) {
        accessService.requireWorkspace(workspaceId, userId, "OWNER", "EDITOR", "VIEWER");
        List<TaskBinding> bindings = canvasMapper.selectWorkspaceActiveTaskBindings(workspaceId);
        List<Long> taskIds = bindings.stream()
                .map(TaskBinding::getTaskId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, RightHandMediaTask> tasks = loadTaskStates(taskIds, false);
        Set<Long> unsettled = new HashSet<>();
        boolean settled = false;
        for (RightHandMediaTask task : tasks.values()) {
            if (!TERMINAL.contains(task.getStatus())) continue;
            try {
                settleTask(task.getId());
                settled |= !CanvasImageEditTaskGuard.isProtectionPending(task) && !isMediaResultPending(task);
            } catch (ServiceException failure) {
                unsettled.add(task.getId());
                log.warn(
                        Messages.get(
                                "log.application_core.canvas.service.impl.canvas_generation_service_impl.1",
                                workspaceId,
                                task.getId()),
                        failure);
            }
        }
        if (settled) {
            bindings = canvasMapper.selectWorkspaceActiveTaskBindings(workspaceId);
            taskIds = bindings.stream()
                    .map(TaskBinding::getTaskId)
                    .filter(Objects::nonNull)
                    .distinct()
                    .toList();
            tasks = loadTaskStates(taskIds, false);
        }

        Map<String, Map<String, Object>> latestByObject = new LinkedHashMap<>();
        List<RightHandRuntimeRun> activeRuns = runtimeRunMapper.selectList(new LambdaQueryWrapper<RightHandRuntimeRun>()
                .eq(RightHandRuntimeRun::getWorkspaceId, workspaceId)
                .eq(RightHandRuntimeRun::getDelFlag, "0")
                .in(RightHandRuntimeRun::getStatus, "CREATED", "RUNNING", "WAITING_INPUT")
                .isNotNull(RightHandRuntimeRun::getNodeObjectId)
                .orderByDesc(RightHandRuntimeRun::getCreateTime, RightHandRuntimeRun::getId));
        for (RightHandRuntimeRun run : activeRuns) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("objectId", run.getNodeObjectId());
            item.put("runId", JsonSafeId.value(run.getId()));
            item.put("taskId", JsonSafeId.value(run.getMediaTaskId()));
            item.put("sourceType", "RUNTIME_RUN");
            item.put("memberType", run.getMemberType());
            item.put("actorUserId", JsonSafeId.value(run.getUserId()));
            item.put("mediaType", run.getOutputKind());
            item.put("status", run.getStatus());
            item.put("inputObjectVersion", run.getNodeVersion());
            item.put("canCancel", Objects.equals(run.getUserId(), userId));
            item.put("createTime", run.getCreateTime());
            item.put("updateTime", run.getUpdateTime());
            latestByObject.put(run.getNodeObjectId(), item);
        }
        for (TaskBinding binding : bindings) {
            if (latestByObject.containsKey(binding.getObjectId())) continue;
            RightHandMediaTask task = binding.getTaskId() == null ? null : tasks.get(binding.getTaskId());
            boolean protectionPending = unsettled.contains(binding.getTaskId())
                    || CanvasImageEditTaskGuard.isProtectionPending(task)
                    || isMediaResultPending(task);
            String status = protectionPending
                    ? "PROCESSING"
                    : task == null ? binding.getStatus() : publicStatus(task.getStatus());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("objectId", binding.getObjectId());
            item.put("taskId", JsonSafeId.value(binding.getTaskId()));
            item.put("operationId", binding.getOperationId());
            item.put("actorUserId", JsonSafeId.value(binding.getActorUserId()));
            item.put("mediaType", binding.getMediaType());
            item.put("status", status);
            Integer queuePosition = mediaConcurrencyLimiter.getModelQueuePosition(task);
            item.put("queuePosition", queuePosition);
            item.put(
                    "eta",
                    task == null || protectionPending ? null : mediaEtaService.estimateMediaTask(task, queuePosition));
            item.put("executionPhase", executionPhase(task, protectionPending));
            item.put("queueWaitReason", mediaConcurrencyLimiter.getCapacityWaitReason(task));
            item.put("inputObjectVersion", binding.getInputObjectVersion());
            item.put("dispatchMode", task == null ? null : task.getDispatchMode());
            item.put(
                    "canCancel",
                    CanvasMediaTaskCancelPolicy.canUserCancel(
                            task, binding.getActorUserId(), userId, protectionPending));
            item.put("createTime", binding.getCreateTime());
            item.put("updateTime", binding.getUpdateTime());
            latestByObject.put(binding.getObjectId(), item);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("workspaceId", JsonSafeId.value(workspaceId));
        result.put("items", new ArrayList<>(latestByObject.values()));
        result.put("total", latestByObject.size());
        return result;
    }

    @Override
    public Map<String, Object> taskHistory(CanvasRequests.TaskHistory request, Long userId) {
        accessService.requireWorkspace(request.getWorkspaceId(), userId, "OWNER", "EDITOR", "VIEWER");
        CanvasObject node = canvasMapper.selectCanvasObject(request.getWorkspaceId(), request.getObjectId());
        if (node == null || node.getDeleted() == 1 || !"NODE".equals(node.getObjectType()))
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.19"));
        int pageNum = request.getPageNum() == null ? 1 : request.getPageNum();
        int pageSize = request.getPageSize() == null ? 20 : request.getPageSize();
        List<TaskBinding> bindings = canvasMapper.selectObjectTaskBindings(
                request.getWorkspaceId(), request.getObjectId(), (pageNum - 1) * pageSize, pageSize);
        List<Long> taskIds = bindings.stream()
                .map(TaskBinding::getTaskId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, RightHandMediaTask> tasksById = loadTaskStates(taskIds, true);
        List<Map<String, Object>> mediaResults =
                taskIds.isEmpty() ? List.of() : canvasMapper.selectMediaResultsByTaskIds(taskIds);
        Map<Long, List<Map<String, Object>>> resultsByTask = new LinkedHashMap<>();
        for (Map<String, Object> result : mediaResults) {
            Long taskId = asLong(result.get("taskId"));
            resultsByTask.computeIfAbsent(taskId, ignored -> new ArrayList<>()).add(result);
        }
        NodeResultSelection selection =
                canvasMapper.selectNodeResultSelection(request.getWorkspaceId(), request.getObjectId());
        List<Map<String, Object>> items = new ArrayList<>();
        for (TaskBinding binding : bindings) {
            RightHandMediaTask task = binding.getTaskId() == null ? null : tasksById.get(binding.getTaskId());
            boolean protectionPending = CanvasImageEditTaskGuard.isProtectionPending(task);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("taskId", JsonSafeId.value(binding.getTaskId()));
            item.put("operationId", binding.getOperationId());
            item.put("actorUserId", JsonSafeId.value(binding.getActorUserId()));
            item.put("mediaType", binding.getMediaType());
            item.put("inputObjectVersion", binding.getInputObjectVersion());
            item.put(
                    "status",
                    task == null
                            ? binding.getStatus()
                            : protectionPending ? "PROCESSING" : publicStatus(task.getStatus()));
            item.put("createTime", binding.getCreateTime());
            item.put("updateTime", binding.getUpdateTime());
            TaskErrorResult failure = protectionPending ? null : taskError(task);
            item.put("errorCode", failure == null ? null : failure.getErrorCode());
            item.put("errorType", failure == null ? null : failure.getErrorType());
            item.put("errorSource", failure == null ? null : failure.getErrorSource());
            item.put("userMessage", failure == null ? null : failure.getUserMessage());
            item.put("retryable", failure != null && failure.isRetryable());
            List<Map<String, Object>> taskResults = new ArrayList<>();
            for (Map<String, Object> stored : resultsByTask.getOrDefault(binding.getTaskId(), List.of())) {
                taskResults.add(resultView(stored, selection));
            }
            if (taskResults.isEmpty()
                    && task != null
                    && ("TEXT".equals(binding.getMediaType()) || isAudioTextResult(task))
                    && task.getResultText() != null) {
                Map<String, Object> textResult = new LinkedHashMap<>();
                textResult.put("resultId", null);
                textResult.put("taskId", JsonSafeId.value(binding.getTaskId()));
                textResult.put("mediaType", "TEXT");
                textResult.put(
                        "textContent", CanvasPlainText.normalize(task.getResultText(), binding.getResultFormat()));
                textResult.put("selected", false);
                textResult.put("persisting", false);
                taskResults.add(textResult);
            }
            if (taskResults.isEmpty() && !protectionPending && binding.getResultUrl() != null) {
                Map<String, Object> fallback = new LinkedHashMap<>();
                fallback.put("resultId", null);
                fallback.put("taskId", JsonSafeId.value(binding.getTaskId()));
                fallback.put("mediaType", binding.getMediaType());
                fallback.put("resultUrl", binding.getResultUrl());
                fallback.put("selected", false);
                fallback.put("persisting", true);
                taskResults.add(fallback);
            }
            item.put("results", taskResults);
            items.add(item);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", items);
        result.put("total", canvasMapper.countObjectTaskBindings(request.getWorkspaceId(), request.getObjectId()));
        LambdaQueryWrapper<RightHandRuntimeRun> runFilter = new LambdaQueryWrapper<RightHandRuntimeRun>()
                .eq(RightHandRuntimeRun::getWorkspaceId, request.getWorkspaceId())
                .eq(RightHandRuntimeRun::getNodeObjectId, request.getObjectId())
                .eq(RightHandRuntimeRun::getDelFlag, "0");
        Long runtimeTotal = runtimeRunMapper.selectCount(runFilter);
        List<RightHandRuntimeRun> runs = runtimeRunMapper.selectList(new LambdaQueryWrapper<RightHandRuntimeRun>()
                .eq(RightHandRuntimeRun::getWorkspaceId, request.getWorkspaceId())
                .eq(RightHandRuntimeRun::getNodeObjectId, request.getObjectId())
                .eq(RightHandRuntimeRun::getDelFlag, "0")
                .orderByDesc(RightHandRuntimeRun::getCreateTime, RightHandRuntimeRun::getId)
                .last("LIMIT " + pageSize + " OFFSET " + ((pageNum - 1) * pageSize)));
        Map<Long, List<RightHandRuntimeRunStep>> stepsByRun = new LinkedHashMap<>();
        if (!runs.isEmpty()) {
            List<Long> runIds = runs.stream().map(RightHandRuntimeRun::getId).toList();
            for (RightHandRuntimeRunStep step :
                    runtimeRunStepMapper.selectList(new LambdaQueryWrapper<RightHandRuntimeRunStep>()
                            .in(RightHandRuntimeRunStep::getRunId, runIds)
                            .eq(RightHandRuntimeRunStep::getDelFlag, "0")
                            .orderByAsc(RightHandRuntimeRunStep::getRunId, RightHandRuntimeRunStep::getStepIndex))) {
                stepsByRun
                        .computeIfAbsent(step.getRunId(), ignored -> new ArrayList<>())
                        .add(step);
            }
        }
        List<Map<String, Object>> runtimeItems = new ArrayList<>();
        for (RightHandRuntimeRun run : runs) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("sourceType", "RUNTIME_RUN");
            item.put("runId", JsonSafeId.value(run.getId()));
            item.put("memberType", run.getMemberType());
            item.put("actorUserId", JsonSafeId.value(run.getUserId()));
            item.put("mediaType", run.getOutputKind());
            item.put("inputObjectVersion", run.getNodeVersion());
            item.put("status", run.getStatus());
            item.put("taskId", JsonSafeId.value(run.getMediaTaskId()));
            item.put("createTime", run.getCreateTime());
            item.put("updateTime", run.getUpdateTime());
            List<Map<String, Object>> runSteps = new ArrayList<>();
            for (RightHandRuntimeRunStep step : stepsByRun.getOrDefault(run.getId(), List.of())) {
                Map<String, Object> stepView = new LinkedHashMap<>();
                stepView.put("stepIndex", step.getStepIndex());
                stepView.put("stepKind", step.getStepKind());
                stepView.put("status", step.getStatus());
                stepView.put("taskId", JsonSafeId.value(step.getMediaTaskId()));
                runSteps.add(stepView);
            }
            item.put("steps", runSteps);
            if ("SUCCEEDED".equals(run.getStatus()) && run.getResultJson() != null) {
                try {
                    com.alibaba.fastjson2.JSONObject preview = JSON.parseObject(run.getResultJson());
                    if ("TEXT".equals(run.getOutputKind()) && preview.get("textContent") instanceof String body) {
                        item.put(
                                "resultPreview",
                                Map.of(
                                        "textContent",
                                        CanvasPlainText.normalize(body, preview.getString("textFormat"))));
                    }
                } catch (RuntimeException invalidStoredResult) {
                    log.warn(Messages.get(
                            "log.application_core.canvas.service.impl.canvas_generation_service_impl.2", run.getId()));
                }
            }
            runtimeItems.add(item);
        }
        result.put("runtimeRuns", runtimeItems);
        result.put("runtimeTotal", runtimeTotal);
        result.put("currentResult", selection == null ? null : selectionView(selection));
        return result;
    }

    @Override
    public Map<String, Object> selectResult(CanvasRequests.SelectResult request, Long userId) {
        return tx().execute(status -> {
            Workspace accessible = accessService.requireWorkspace(request.getWorkspaceId(), userId, "OWNER", "EDITOR");
            Workspace workspace = canvasMapper.selectWorkspaceForUpdate(accessible.getId());
            if (workspace == null)
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.20"));
            String requestHash = sha256(JSON.toJSONString(Map.of(
                    "objectId",
                    request.getObjectId(),
                    "expectedVersion",
                    request.getExpectedVersion(),
                    "resultId",
                    request.getResultId())));
            Operation duplicate = canvasMapper.selectOperation(workspace.getId(), request.getOperationId());
            if (duplicate != null) {
                if (!requestHash.equals(duplicate.getPayloadHash())
                        || !"RESULT_SELECTED".equals(duplicate.getOperationType())) {
                    throw new ServiceException(Messages.get(
                            "error.application_core.canvas.service.impl.canvas_generation_service_impl.21"));
                }
                return JSON.parseObject(duplicate.getPayloadJson(), LinkedHashMap.class);
            }
            collaborationService.requireEditFence(
                    workspace.getId(), request.getObjectId(), request.getSessionId(), request.getLockToken(), userId);
            CanvasObject node = requireNode(workspace.getId(), request.getObjectId(), request.getExpectedVersion());
            Map<String, Object> mediaResult =
                    canvasMapper.selectMediaResultForNode(workspace.getId(), node.getObjectId(), request.getResultId());
            if (mediaResult == null)
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.22"));
            if (isAudioNode(JSON.parseObject(node.getContentJson()))
                    && !"AUDIO".equalsIgnoreCase(Objects.toString(mediaResult.get("mediaType"), "")))
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.23"));
            Long inputVersion = asLong(mediaResult.get("inputObjectVersion"));
            Long taskId = asLong(mediaResult.get("taskId"));
            NodeResultSelection selection =
                    canvasMapper.selectNodeResultSelection(workspace.getId(), node.getObjectId());
            if (selection == null) {
                selection = new NodeResultSelection();
                selection.setProjectId(workspace.getProjectId());
                selection.setWorkspaceId(workspace.getId());
                selection.setObjectId(node.getObjectId());
                selection.setTaskId(taskId);
                selection.setResultId(request.getResultId());
                selection.setInputObjectVersion(inputVersion);
                selection.setSelectionVersion(1L);
                selection.setLastActorUserId(userId);
                if (canvasMapper.insertNodeResultSelection(selection) != 1)
                    throw new ServiceException(Messages.get(
                            "error.application_core.canvas.service.impl.canvas_generation_service_impl.24"));
            } else {
                if (canvasMapper.updateNodeResultSelection(
                                workspace.getId(),
                                node.getObjectId(),
                                taskId,
                                request.getResultId(),
                                inputVersion,
                                userId)
                        != 1)
                    throw new ServiceException(Messages.get(
                            "error.application_core.canvas.service.impl.canvas_generation_service_impl.24"));
                selection = canvasMapper.selectNodeResultSelection(workspace.getId(), node.getObjectId());
            }
            return persistResultSelectionEvent(
                    workspace, selection, request.getOperationId(), requestHash, "RESULT_SELECTED", userId);
        });
    }

    @Override
    public Map<String, Object> adoptTextResult(CanvasRequests.AdoptTextResult request, Long userId) {
        Workspace authorized = accessService.requireWorkspace(request.getWorkspaceId(), userId, "OWNER", "EDITOR");
        RightHandRuntimeRun run = runtimeRunMapper.selectById(request.getRunId());
        if (run == null
                || !"0".equals(run.getDelFlag())
                || !Objects.equals(run.getUserId(), userId)
                || !Objects.equals(run.getWorkspaceId(), request.getWorkspaceId())
                || !Objects.equals(run.getProjectId(), authorized.getProjectId())
                || !Set.of("AGENT", "SKILL").contains(run.getMemberType())
                || !"TEXT".equals(run.getOutputKind())
                || !"SUCCEEDED".equals(run.getStatus())
                || run.getNodeObjectId() == null
                || run.getNodeVersion() == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.25"));
        }
        if (run.getMediaTaskId() != null) {
            RightHandMediaTask source = mediaTaskMapper.selectById(run.getMediaTaskId());
            Long linkedSteps = runtimeRunStepMapper.selectCount(new LambdaQueryWrapper<RightHandRuntimeRunStep>()
                    .eq(RightHandRuntimeRunStep::getRunId, run.getId())
                    .eq(RightHandRuntimeRunStep::getMediaTaskId, run.getMediaTaskId())
                    .eq(RightHandRuntimeRunStep::getDelFlag, "0"));
            if (source == null
                    || !Objects.equals(source.getUserId(), userId)
                    || !Objects.equals(source.getProjectId(), run.getProjectId())
                    || !"RUNTIME_RUN".equals(source.getBizTaskType())
                    || !Objects.equals(source.getBizTaskId(), run.getId())
                    || !"SUCCEEDED".equals(source.getStatus())
                    || linkedSteps == 0) {
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.26"));
            }
        }
        boolean create = "CREATE_NODE".equals(request.getMode());
        if (create
                ? request.getExpectedVersion() != 0 || request.getObjectId().equals(run.getNodeObjectId())
                : !request.getObjectId().equals(run.getNodeObjectId())
                        || !Objects.equals(request.getExpectedVersion(), run.getNodeVersion())) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.27"));
        }
        String requestHash = sha256(JSON.toJSONString(List.of(
                run.getId(),
                request.getMode(),
                request.getObjectId(),
                request.getExpectedVersion(),
                Objects.toString(request.getTitle(), ""))));
        Operation previous = canvasMapper.selectOperation(request.getWorkspaceId(), request.getOperationId());
        if (previous != null) {
            Map<String, Object> previousResult = JSON.parseObject(previous.getPayloadJson(), LinkedHashMap.class);
            Object previousHash = null;
            Object objects = previousResult.get("objects");
            if (objects instanceof List<?> list
                    && !list.isEmpty()
                    && list.get(0) instanceof Map<?, ?> item
                    && item.get("content") instanceof Map<?, ?> content
                    && content.get("adoption") instanceof Map<?, ?> adoption) {
                previousHash = adoption.get("requestHash");
            }
            if (!"MUTATE".equals(previous.getOperationType())
                    || !requestHash.equals(previousHash)
                    || !Objects.equals(previous.getActorUserId(), userId)) {
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.21"));
            }
            return previousResult;
        }
        if (run.getResultJson() == null)
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.28"));
        com.alibaba.fastjson2.JSONObject output = JSON.parseObject(run.getResultJson());
        Object raw = output.get("textContent");
        if (!(raw instanceof String body))
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.28"));
        String plain = CanvasPlainText.normalize(body, output.getString("textFormat"));
        CanvasObject target = canvasMapper.selectCanvasObject(request.getWorkspaceId(), request.getObjectId());
        if (!create) {
            if (target == null
                    || target.getDeleted() == 1
                    || !"NODE".equals(target.getObjectType())
                    || !Objects.equals(target.getObjectVersion(), request.getExpectedVersion())) {
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.29"));
            }
            com.alibaba.fastjson2.JSONObject content = JSON.parseObject(target.getContentJson());
            if (!"TEXT".equalsIgnoreCase(content.getString("nodeType")))
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.30"));
            if ("APPEND".equals(request.getMode())) {
                String prior = CanvasPlainText.normalize(
                        content.getString("textContent") == null
                                ? Objects.toString(content.get("content"), "")
                                : content.getString("textContent"),
                        content.getString("textFormat"));
                plain = prior + (prior.isEmpty() || plain.isEmpty() ? "" : "\n") + plain;
            }
        } else if (target != null && target.getDeleted() == 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.31"));
        }
        if (plain.length() > 65536)
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.32"));
        Map<String, Object> adoption = new LinkedHashMap<>();
        adoption.put("sourceType", "RUNTIME_RUN");
        adoption.put("sourceRunId", run.getId().toString());
        adoption.put("mode", request.getMode());
        adoption.put("requestHash", requestHash);
        Map<String, Object> payload = new LinkedHashMap<>();
        if (create) {
            payload.put("nodeType", "TEXT");
            payload.put("title", request.getTitle() == null ? "文本结果" : request.getTitle());
        }
        payload.put("textContent", plain);
        payload.put("adoption", adoption);
        CanvasRequests.Mutation mutation = new CanvasRequests.Mutation();
        mutation.setObjectId(request.getObjectId());
        mutation.setObjectType("NODE");
        mutation.setAction(create ? "UPSERT" : "PATCH");
        mutation.setExpectedVersion(request.getExpectedVersion());
        mutation.setLockToken(request.getLockToken());
        mutation.setPayload(payload);
        CanvasRequests.Mutate mutate = new CanvasRequests.Mutate();
        mutate.setWorkspaceId(request.getWorkspaceId());
        mutate.setSessionId(request.getSessionId());
        mutate.setOperationId(request.getOperationId());
        mutate.setMutations(List.of(mutation));
        Map<String, Object> result = projectService.mutate(mutate, userId);
        return result;
    }

    @EventListener
    public void onMediaTaskCompleted(MediaTaskCompletedEvent event) {
        try {
            settleTask(event.getTaskId());
        } catch (RuntimeException ex) {
            log.warn(
                    Messages.get(
                            "log.application_core.canvas.service.impl.canvas_generation_service_impl.3",
                            event.getTaskId()),
                    ex);
        }
    }

    /** Pushes a real upstream RUNNING transition to canvas viewers over the existing collaboration socket. */
    @EventListener
    public void onMediaTaskProgress(MediaTaskProgressEvent event) {
        TaskBinding binding = canvasMapper.selectTaskBinding(event.getTaskId());
        if (binding == null) return;
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("type", "TASK_PROGRESS");
            payload.put("workspaceId", JsonSafeId.value(binding.getWorkspaceId()));
            payload.put("taskId", JsonSafeId.value(binding.getTaskId()));
            payload.put("objectId", binding.getObjectId());
            payload.put("inputObjectVersion", JsonSafeId.value(binding.getInputObjectVersion()));
            payload.put("operationId", binding.getOperationId());
            payload.put("actorUserId", JsonSafeId.value(binding.getActorUserId()));
            payload.put("mediaType", binding.getMediaType());
            payload.put("status", event.getStatus());
            collaborationService.publishWorkspaceEvent(binding.getWorkspaceId(), JSON.toJSONString(payload));
        } catch (RuntimeException ex) {
            log.warn(
                    Messages.get(
                            "log.application_core.canvas.service.impl.canvas_generation_service_impl.6",
                            event.getTaskId()),
                    ex);
        }
    }

    @EventListener
    public void onMediaTaskOssPersisted(MediaTaskOssPersistedEvent event) {
        settleTask(event.getTaskId());
    }

    public void settleTask(Long taskId) {
        TransactionTemplate settlementTx = tx();
        settlementTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        settlementTx.executeWithoutResult(status -> {
            TaskBinding binding = canvasMapper.selectTaskBinding(taskId);
            if (binding == null) return;
            RightHandMediaTask task = mediaTaskMapper.selectById(taskId);
            if (task == null || !TERMINAL.contains(task.getStatus())) return;
            if (!Objects.equals(binding.getActorUserId(), task.getUserId())
                    || !Objects.equals(binding.getProjectId(), task.getProjectId())) {
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.33"));
            }
            if (CanvasImageEditTaskGuard.isProtectionPending(task)) {
                collaborationService.renewTaskLock(binding.getWorkspaceId(), binding.getObjectId(), taskId);
                canvasMapper.touchTaskBinding(binding.getId());
                return;
            }
            if (isMediaResultPending(task)) {
                collaborationService.renewTaskLock(binding.getWorkspaceId(), binding.getObjectId(), taskId);
                canvasMapper.touchTaskBinding(binding.getId());
                return;
            }
            String resultMediaType = resultMediaType(binding, task);
            if ("SUCCEEDED".equals(task.getStatus())
                    && !isAudioTextResult(task)
                    && RESOURCE_MEDIA_TYPES.contains(binding.getMediaType())) {
                if (!matchesTaskMedia(binding, task)) {
                    throw new ServiceException(Messages.get(
                            "error.application_core.canvas.service.impl.canvas_generation_service_impl.34"));
                }
                boolean layerSplit = isLayerSplitTask(task);
                int maximum = layerSplit
                        ? (cn.tolim.righthand.application.core.media.util.Seedream55.matches(task.getModelName())
                                ? cn.tolim.righthand.application.core.media.util.Seedream55.MAX_LAYER_IMAGES
                                : 17)
                        : 50;
                registerMediaResults(binding, resultMediaType, layerSplit, maximum);
            }
            String resultUrl =
                    "SUCCEEDED".equals(task.getStatus()) ? firstNonBlank(task.getOssUrl(), task.getOriginUrl()) : null;
            int changed = canvasMapper.completeTaskBinding(taskId, task.getStatus(), resultUrl);
            if (changed == 1) {
                binding.setStatus(task.getStatus());
                binding.setResultUrl(resultUrl);
                persistTaskEventTx(binding, mediaGenerationService.queryTaskLocal(taskId), "TASK_TERMINAL");
            }
            if ("SUCCEEDED".equals(task.getStatus())) {
                if (isAudioTextResult(task)
                        || "TEXT".equals(binding.getMediaType()) && !"RUNTIME_RUN".equals(task.getBizTaskType())) {
                    autoApplyText(binding, task);
                } else autoSelectResult(binding, resultMediaType);
            }
            afterCommit(() ->
                    collaborationService.releaseTaskLock(binding.getWorkspaceId(), binding.getObjectId(), taskId));
        });
    }

    private boolean matchesTaskMedia(TaskBinding binding, RightHandMediaTask task) {
        if (Objects.equals(binding.getMediaType(), task.getMediaType())) return true;
        if (toolRegistries == null
                || !cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext.isBudgetManagedBizTaskType(
                        task.getBizTaskType())
                || task.getBizTaskId() == null) return false;
        var step = runtimeRunStepMapper.selectById(task.getBizTaskId());
        if (step == null || step.getToolCode() == null || !Objects.equals(step.getMediaTaskId(), task.getId()))
            return false;
        var toolRegistry = toolRegistries.getObject();
        var output = toolRegistry.billingMediaType(step.getToolCode());
        return output != null
                && output.name().equals(binding.getMediaType())
                && Objects.equals(toolRegistry.persistedMediaType(step.getToolCode()), task.getMediaType());
    }

    private static boolean isAudioNode(com.alibaba.fastjson2.JSONObject content) {
        String type = content.getString("nodeType");
        return "AUDIO".equalsIgnoreCase(type) || "VOICE".equalsIgnoreCase(type);
    }

    private boolean isAudioTextResult(RightHandMediaTask task) {
        if (task == null || !"AUDIO".equals(task.getMediaType()) || task.getResultText() == null) return false;
        try {
            String code = JSON.parseObject(task.getRequestJson()).getString("capabilityCode");
            return Set.of("post_lyrics_generate", "post_lyrics_extend", "post_lyrics_generation")
                    .contains(code);
        } catch (RuntimeException invalid) {
            return false;
        }
    }

    private boolean isLayerSplitTask(RightHandMediaTask task) {
        if (task == null || task.getRequestJson() == null) return false;
        try {
            return "image_layer_decomposition"
                    .equals(JSON.parseObject(task.getRequestJson()).getString("capabilityCode"));
        } catch (RuntimeException invalid) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.35"));
        }
    }

    private boolean isMediaResultPending(RightHandMediaTask task) {
        return task != null
                && task.getMediaType() != null
                && "SUCCEEDED".equals(task.getStatus())
                && (RESOURCE_MEDIA_TYPES.contains(task.getMediaType()) || "COMPOSE".equals(task.getMediaType()))
                && (task.getOssUrl() == null || task.getOssUrl().isBlank());
    }

    private static String resultMediaType(TaskBinding binding, RightHandMediaTask task) {
        String taskType = binding.getMediaType();
        if (!"VIDEO".equals(taskType) || !"VIDEO".equals(task.getMediaType()) || isBlank(task.getRequestJson())) {
            return taskType;
        }
        try {
            var request = JSON.parseObject(task.getRequestJson());
            String capability = request == null ? null : request.getString("capabilityCode");
            if (capability != null && AUDIO_TRACK_OUTPUT_CAPABILITIES.contains(capability)) return "AUDIO";
        } catch (com.alibaba.fastjson2.JSONException invalidSnapshot) {
        }
        return taskType;
    }

    private void registerMediaResults(TaskBinding binding, String resultMediaType, boolean layerSplit, int maximum) {
        List<Map<String, Object>> results = canvasMapper.selectMediaResultsByTaskIds(List.of(binding.getTaskId()));
        if (results.isEmpty() || results.size() > maximum) {
            throw new ServiceException(
                    layerSplit
                            ? Messages.get(
                                    "error.application_core.canvas.service.impl.canvas_generation_service_impl.60")
                            : Messages.get(
                                    "error.application_core.canvas.service.impl.canvas_generation_service_impl.61"));
        }
        for (Map<String, Object> stored : results) {
            Long resultId = asLong(stored.get("resultId"));
            String ossUrl = Objects.toString(stored.get("ossUrl"), "");
            String metadataJson = Objects.toString(stored.get("metadataJson"), "");
            String mediaType = Objects.toString(stored.get("mediaType"), "").toUpperCase();
            if (resultId == null
                    || ossUrl.isBlank()
                    || layerSplit && metadataJson.isBlank()
                    || !(RESOURCE_MEDIA_TYPES.contains(mediaType)
                            || "AUDIO".equals(binding.getMediaType()) && "FILE".equals(mediaType))
                    || !"AUDIO".equals(binding.getMediaType()) && !Objects.equals(resultMediaType, mediaType)) {
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.36"));
            }
            CanvasResource resource = new CanvasResource();
            resource.setProjectId(binding.getProjectId());
            resource.setWorkspaceId(binding.getWorkspaceId());
            resource.setOwnerUserId(binding.getActorUserId());
            resource.setSourceType("MEDIA_RESULT");
            resource.setSourceId(resultId);
            resource.setMediaType("FILE".equals(mediaType) ? "DOCUMENT" : mediaType);
            resource.setStorageUrl(ossUrl);
            resource.setFileSize(asLong(stored.get("fileSize")));
            resource.setMimeType(
                    firstNonBlank(Objects.toString(stored.get("mimeType"), null), layerSplit ? "image/png" : null));
            resource.setMetadataJson(metadataJson.isBlank() ? null : metadataJson);
            resource.setStatus("ACTIVE");
            if (canvasMapper.insertCanvasResource(resource) != 1
                    && canvasMapper.selectCanvasResourceBySource(binding.getWorkspaceId(), "MEDIA_RESULT", resultId)
                            == null) {
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.37"));
            }
        }
    }

    @Override
    public void reconcileBoundTasks() {
        for (TaskBinding binding : canvasMapper.selectCanvasTaskReconcileCandidates(100)) {
            RLock submitLock =
                    redissonClient.getLock(submitLockName(binding.getWorkspaceId(), binding.getOperationId()));
            boolean locked = false;
            try {
                locked = submitLock.tryLock();
                if (!locked) continue;
                if (binding.getTaskId() == null) {
                    RightHandMediaTask recovered = findTask(binding.getCallId());
                    if (recovered != null) {
                        bindSubmittedTask(binding, recovered, binding.getActorUserId());
                    } else if (isStaleSubmitting(binding)) {
                        failStaleTaskIntent(binding);
                    }
                    continue;
                }
                RightHandMediaTask task = mediaTaskMapper.selectById(binding.getTaskId());
                if (task != null && TERMINAL.contains(task.getStatus())) settleTask(task.getId());
                else {
                    collaborationService.renewTaskLock(
                            binding.getWorkspaceId(), binding.getObjectId(), binding.getTaskId());
                    canvasMapper.touchTaskBinding(binding.getId());
                }
            } catch (RuntimeException e) {
                log.warn(
                        Messages.get(
                                "log.application_core.canvas.service.impl.canvas_generation_service_impl.4",
                                binding.getId(),
                                binding.getTaskId()),
                        e);
            } finally {
                if (locked && submitLock.isHeldByCurrentThread()) submitLock.unlock();
            }
        }
    }

    private void failTaskIntent(TaskBinding binding) {
        tx().executeWithoutResult(status -> {
            if (canvasMapper.failTaskIntent(binding.getId()) == 1) {
                afterCommit(() -> collaborationService.releasePendingTaskLock(
                        binding.getWorkspaceId(),
                        binding.getObjectId(),
                        binding.getActorUserId(),
                        binding.getOperationId()));
            }
        });
    }

    private void failStaleTaskIntent(TaskBinding binding) {
        Date cutoff = new Date(System.currentTimeMillis() - SUBMIT_INTENT_TIMEOUT_MILLIS);
        tx().executeWithoutResult(status -> {
            if (canvasMapper.failStaleTaskIntent(binding.getId(), cutoff) == 1) {
                log.warn(Messages.get(
                        "log.application_core.canvas.service.impl.canvas_generation_service_impl.5",
                        binding.getId(),
                        binding.getCallId()));
                afterCommit(() -> collaborationService.releasePendingTaskLock(
                        binding.getWorkspaceId(),
                        binding.getObjectId(),
                        binding.getActorUserId(),
                        binding.getOperationId()));
            }
        });
    }

    private static boolean isStaleSubmitting(TaskBinding binding) {
        return binding.getCreateTime() != null
                && binding.getCreateTime().getTime() <= System.currentTimeMillis() - SUBMIT_INTENT_TIMEOUT_MILLIS;
    }

    private static String submitLockName(Long workspaceId, String operationId) {
        return "canvas:generate:submit:" + workspaceId + ":" + operationId;
    }

    private void persistTaskEventTx(TaskBinding binding, MediaTaskResponse response, String eventType) {
        Workspace workspace = canvasMapper.selectWorkspaceForUpdate(binding.getWorkspaceId());
        if (workspace == null) return;
        String operationId = eventType + ":" + binding.getTaskId();
        if (canvasMapper.selectOperation(workspace.getId(), operationId) != null) return;
        if (canvasMapper.applyWorkspaceDelta(workspace.getId(), 0, 0, 0, 0L) != 1)
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.38"));
        Workspace updated = canvasMapper.selectWorkspace(workspace.getId());
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("type", eventType);
        event.put("workspaceId", JsonSafeId.value(binding.getWorkspaceId()));
        event.put("taskId", JsonSafeId.value(binding.getTaskId()));
        event.put("objectId", binding.getObjectId());
        event.put("inputObjectVersion", binding.getInputObjectVersion());
        event.put("operationId", binding.getOperationId());
        event.put("actorUserId", JsonSafeId.value(binding.getActorUserId()));
        event.put("mediaType", binding.getMediaType());
        event.put("status", response == null ? binding.getStatus() : response.getStatus());
        event.put("eta", response == null ? null : response.getEta());
        event.put(
                "resultUrl",
                response == null
                        ? binding.getResultUrl()
                        : firstNonBlank(response.getOssUrl(), response.getOriginUrl()));
        event.put("errorCode", response == null ? null : response.getErrorCode());
        event.put("userMessage", response == null ? null : response.getUserMessage());
        event.put("revision", updated.getRevision());
        event.put("eventSeq", updated.getEventSeq());
        String json = JSON.toJSONString(event);
        Operation operation = new Operation();
        operation.setProjectId(binding.getProjectId());
        operation.setWorkspaceId(binding.getWorkspaceId());
        operation.setOperationId(operationId);
        operation.setActorUserId(binding.getActorUserId());
        operation.setWorkspaceRevision(updated.getRevision());
        operation.setEventSeq(updated.getEventSeq());
        operation.setOperationType(eventType);
        operation.setPayloadJson(json);
        operation.setPayloadHash(sha256(json));
        operation.setCreateTime(new Date());
        canvasMapper.insertOperation(operation);
        afterCommit(() -> collaborationService.publishWorkspaceEvent(binding.getWorkspaceId(), json));
    }

    private void autoApplyText(TaskBinding binding, RightHandMediaTask task) {
        if (task.getResultText() == null) return;
        String operationId = "TEXT_AUTO:" + binding.getTaskId();
        if (canvasMapper.selectOperation(binding.getWorkspaceId(), operationId) != null) return;
        Workspace workspace = canvasMapper.selectWorkspaceForUpdate(binding.getWorkspaceId());
        if (workspace == null) return;
        CanvasObject node = canvasMapper.selectCanvasObjectForUpdate(binding.getWorkspaceId(), binding.getObjectId());
        if (node == null
                || node.getDeleted() == 1
                || !"NODE".equals(node.getObjectType())
                || !Objects.equals(node.getObjectVersion(), binding.getInputObjectVersion())) return;
        com.alibaba.fastjson2.JSONObject content = JSON.parseObject(node.getContentJson());
        if (!"TEXT".equalsIgnoreCase(content.getString("nodeType"))
                && !(isAudioTextResult(task) && isAudioNode(content))) return;
        String plain = CanvasPlainText.normalize(task.getResultText(), binding.getResultFormat());
        if (plain.length() > 65536) return;
        content.put("textContent", plain);
        if (isAudioTextResult(task)) {
            var metadata = content.getJSONObject("metadata");
            if (metadata == null) {
                metadata = new com.alibaba.fastjson2.JSONObject();
                content.put("metadata", metadata);
            }
            var stored = metadata.getJSONObject("studioData");
            if (stored == null) {
                stored = new com.alibaba.fastjson2.JSONObject();
                metadata.put("studioData", stored);
            }
            stored.put("audioTextTaskId", task.getId().toString());
            var selection = canvasMapper.selectNodeResultSelection(binding.getWorkspaceId(), binding.getObjectId());
            stored.put("audioTextSelectionVersion", selection == null ? 0 : selection.getSelectionVersion());
        }
        content.remove("textFormat");
        content.remove("content");
        String json = content.toJSONString();
        long delta = json.getBytes(StandardCharsets.UTF_8).length
                - node.getContentJson().getBytes(StandardCharsets.UTF_8).length;
        if (json.getBytes(StandardCharsets.UTF_8).length > 128 * 1024) return;
        Long fence = canvasMapper.selectObjectFenceForUpdate(binding.getWorkspaceId(), binding.getObjectId());
        if (fence == null || node.getLockFence() == null || fence < node.getLockFence()) return;
        if (canvasMapper.updateCanvasObject(
                        binding.getWorkspaceId(),
                        binding.getObjectId(),
                        node.getObjectVersion(),
                        json,
                        sha256(json),
                        0,
                        binding.getActorUserId(),
                        fence)
                != 1) return;
        if (canvasMapper.applyWorkspaceDelta(binding.getWorkspaceId(), 0, 0, 0, delta) != 1) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.39"));
        }
        Workspace updated = canvasMapper.selectWorkspace(binding.getWorkspaceId());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("revision", updated.getRevision());
        data.put("eventSeq", updated.getEventSeq());
        data.put("objectId", binding.getObjectId());
        data.put("objectVersion", node.getObjectVersion() + 1);
        data.put("taskId", JsonSafeId.value(binding.getTaskId()));
        data.put("textContent", plain);
        Operation operation = new Operation();
        operation.setProjectId(binding.getProjectId());
        operation.setWorkspaceId(binding.getWorkspaceId());
        operation.setOperationId(operationId);
        operation.setActorUserId(binding.getActorUserId());
        operation.setWorkspaceRevision(updated.getRevision());
        operation.setEventSeq(updated.getEventSeq());
        operation.setOperationType("TEXT_AUTO_APPLIED");
        operation.setPayloadJson(JSON.toJSONString(data));
        operation.setPayloadHash(sha256(binding.getTaskId() + ":" + binding.getInputObjectVersion()));
        if (canvasMapper.insertOperation(operation) != 1)
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.40"));
        OperationObject snapshot = new OperationObject();
        snapshot.setOperationRowId(operation.getId());
        snapshot.setProjectId(binding.getProjectId());
        snapshot.setWorkspaceId(binding.getWorkspaceId());
        snapshot.setOperationId(operationId);
        snapshot.setObjectId(binding.getObjectId());
        snapshot.setObjectType("NODE");
        snapshot.setBeforeVersion(node.getObjectVersion());
        snapshot.setAfterVersion(node.getObjectVersion() + 1);
        snapshot.setBeforeDeleted(0);
        snapshot.setAfterDeleted(0);
        snapshot.setBeforeContentJson(node.getContentJson());
        if (canvasMapper.insertOperationObjects(List.of(snapshot)) != 1)
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.41"));
        Map<String, Object> event = new LinkedHashMap<>(data);
        event.put("type", "TEXT_AUTO_APPLIED");
        event.put("operationId", operationId);
        afterCommit(
                () -> collaborationService.publishWorkspaceEvent(binding.getWorkspaceId(), JSON.toJSONString(event)));
    }

    private void autoSelectResult(TaskBinding binding, String resultMediaType) {
        if (binding.getTaskId() == null) return;
        List<Map<String, Object>> results = canvasMapper.selectMediaResultsByTaskIds(List.of(binding.getTaskId()));
        if (results.isEmpty()) return;
        Workspace workspace = canvasMapper.selectWorkspaceForUpdate(binding.getWorkspaceId());
        if (workspace == null) return;
        CanvasObject node = canvasMapper.selectCanvasObjectForUpdate(binding.getWorkspaceId(), binding.getObjectId());
        if (node == null
                || node.getDeleted() == 1
                || !Objects.equals(node.getObjectVersion(), binding.getInputObjectVersion())) return;
        NodeResultSelection existing =
                canvasMapper.selectNodeResultSelection(binding.getWorkspaceId(), binding.getObjectId());
        if (existing != null && Objects.equals(existing.getInputObjectVersion(), node.getObjectVersion())) return;
        Map<String, Object> primary = results.stream()
                .filter(result -> Objects.equals(resultMediaType, result.get("mediaType")))
                .findFirst()
                .orElse(null);
        if (primary == null) return;
        Long resultId = asLong(primary.get("resultId"));
        if (resultId == null) return;
        NodeResultSelection selection = new NodeResultSelection();
        selection.setProjectId(binding.getProjectId());
        selection.setWorkspaceId(binding.getWorkspaceId());
        selection.setObjectId(binding.getObjectId());
        selection.setTaskId(binding.getTaskId());
        selection.setResultId(resultId);
        selection.setInputObjectVersion(binding.getInputObjectVersion());
        selection.setSelectionVersion(1L);
        selection.setLastActorUserId(binding.getActorUserId());
        if (existing == null) {
            if (canvasMapper.insertNodeResultSelection(selection) != 1) return;
        } else {
            if (canvasMapper.updateNodeResultSelection(
                            binding.getWorkspaceId(),
                            binding.getObjectId(),
                            binding.getTaskId(),
                            resultId,
                            binding.getInputObjectVersion(),
                            binding.getActorUserId())
                    != 1) return;
            selection = canvasMapper.selectNodeResultSelection(binding.getWorkspaceId(), binding.getObjectId());
        }
        String operationId = "RESULT_AUTO:" + binding.getTaskId() + ":" + resultId;
        String requestHash = sha256(operationId);
        if (canvasMapper.selectOperation(workspace.getId(), operationId) == null) {
            persistResultSelectionEvent(
                    workspace, selection, operationId, requestHash, "RESULT_AUTO_SELECTED", binding.getActorUserId());
        }
    }

    private Map<String, Object> persistResultSelectionEvent(
            Workspace workspace,
            NodeResultSelection selection,
            String operationId,
            String requestHash,
            String eventType,
            Long actorUserId) {
        if (canvasMapper.applyWorkspaceDelta(workspace.getId(), 0, 0, 0, 0L) != 1)
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.38"));
        Workspace updated = canvasMapper.selectWorkspace(workspace.getId());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("objectId", selection.getObjectId());
        result.put("taskId", JsonSafeId.value(selection.getTaskId()));
        result.put("resultId", JsonSafeId.value(selection.getResultId()));
        result.put("inputObjectVersion", selection.getInputObjectVersion());
        result.put("selectionVersion", selection.getSelectionVersion());
        result.put("revision", updated.getRevision());
        result.put("eventSeq", updated.getEventSeq());
        String json = JSON.toJSONString(result);
        Operation operation = new Operation();
        operation.setProjectId(workspace.getProjectId());
        operation.setWorkspaceId(workspace.getId());
        operation.setOperationId(operationId);
        operation.setActorUserId(actorUserId);
        operation.setWorkspaceRevision(updated.getRevision());
        operation.setEventSeq(updated.getEventSeq());
        operation.setOperationType(eventType);
        operation.setPayloadJson(json);
        operation.setPayloadHash(requestHash);
        operation.setCreateTime(new Date());
        if (canvasMapper.insertOperation(operation) != 1)
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.42"));
        Map<String, Object> event = new LinkedHashMap<>(result);
        event.put("type", eventType);
        event.put("operationId", operationId);
        event.put("actorUserId", JsonSafeId.value(actorUserId));
        afterCommit(() -> collaborationService.publishWorkspaceEvent(workspace.getId(), JSON.toJSONString(event)));
        return result;
    }

    private Map<String, Object> resultView(Map<String, Object> stored, NodeResultSelection selection) {
        Map<String, Object> result = new LinkedHashMap<>();
        Long resultId = asLong(stored.get("resultId"));
        boolean protectionPending = CanvasImageEditTaskGuard.isProtectionPending(
                Objects.toString(stored.get("taskStatus"), null),
                Objects.toString(stored.get("taskOssUrl"), null),
                Objects.toString(stored.get("taskRequestJson"), null));
        result.put("resultId", JsonSafeId.value(resultId));
        result.put("taskId", JsonSafeId.value(asLong(stored.get("taskId"))));
        result.put("resultIndex", stored.get("resultIndex"));
        result.put("mediaType", stored.get("mediaType"));
        result.put(
                "resultUrl",
                protectionPending
                        ? null
                        : mediaUrlResolver.toFullUrl(firstNonBlank(
                                Objects.toString(stored.get("ossUrl"), null),
                                Objects.toString(stored.get("originUrl"), null))));
        result.put("mimeType", stored.get("mimeType"));
        result.put("fileSize", stored.get("fileSize"));
        result.put("resourceId", JsonSafeId.value(asLong(stored.get("resourceId"))));
        result.put(
                "metadata",
                stored.get("metadataJson") == null
                        ? Map.of()
                        : JSON.parseObject(Objects.toString(stored.get("metadataJson"))));
        result.put("durationSeconds", stored.get("durationSeconds"));
        result.put("selected", selection != null && Objects.equals(selection.getResultId(), resultId));
        result.put(
                "persisting",
                protectionPending
                        || stored.get("ossUrl") == null
                        || Objects.toString(stored.get("ossUrl"), "").isBlank());
        return result;
    }

    private static Map<String, Object> selectionView(NodeResultSelection selection) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("taskId", JsonSafeId.value(selection.getTaskId()));
        result.put("resultId", JsonSafeId.value(selection.getResultId()));
        result.put("inputObjectVersion", selection.getInputObjectVersion());
        result.put("selectionVersion", selection.getSelectionVersion());
        result.put("updateTime", selection.getUpdateTime());
        return result;
    }

    private static Long asLong(Object value) {
        if (value == null) return null;
        if (value instanceof Number number) return number.longValue();
        try {
            return Long.parseLong(value.toString());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private MediaTaskResponse visibleTask(TaskBinding binding, Long viewerUserId) {
        if (binding.getTaskId() == null)
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.43"));
        MediaTaskResponse response = mediaGenerationService.queryTaskLocal(binding.getTaskId());
        if (response == null)
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.44"));
        RightHandMediaTask stored = mediaTaskMapper.selectById(binding.getTaskId());
        boolean saving = isMediaResultPending(stored) || CanvasImageEditTaskGuard.isProtectionPending(stored);
        response.setExecutionPhase(executionPhase(stored, saving));
        if (stored != null && "QUEUED".equals(stored.getStatus())) {
            Integer position = mediaConcurrencyLimiter.getModelQueuePosition(stored);
            response.setQueuePosition(position);
            response.setEta(mediaEtaService.estimateMediaTask(stored, position));
            response.setQueueWaitReason(mediaConcurrencyLimiter.getCapacityWaitReason(stored));
        }
        if (saving) {
            response.setEta(null);
            response.setStatus("PROCESSING");
            response.setOriginUrl(null);
            response.setOssUrl(null);
        }
        if ("TEXT".equals(binding.getMediaType()) && response.getTextContent() != null) {
            response.setTextContent(CanvasPlainText.normalize(response.getTextContent(), binding.getResultFormat()));
        }
        if (!Objects.equals(binding.getActorUserId(), viewerUserId)) {
            response.setBillingStatus(null);
            response.setPreHoldAmount(null);
            response.setActualCost(null);
            response.setBillingMode(null);
            response.setRefundStatus(null);
        }
        return withCanvasIdentity(response, binding, viewerUserId);
    }

    private static String executionPhase(RightHandMediaTask task, boolean saving) {
        if (saving) return "SAVING_MEDIA";
        if (task == null || TERMINAL.contains(task.getStatus())) return null;
        if ("QUEUED".equals(task.getStatus())) return "WAITING_FOR_CAPACITY";
        if ("RUNNING".equals(task.getStatus())) return null;
        if ("PENDING".equals(task.getStatus()) && "HEART_ASYNC".equals(task.getDispatchMode())) return null;
        if (task.getUpstreamAcceptTime() != null || !isBlank(task.getProviderTaskId())) return "UPSTREAM_PROCESSING";
        return "SUBMITTING";
    }

    private MediaTaskResponse withCanvasIdentity(MediaTaskResponse response, TaskBinding binding, Long viewerUserId) {
        response.setWorkspaceId(String.valueOf(binding.getWorkspaceId()));
        response.setObjectId(binding.getObjectId());
        response.setInputObjectVersion(binding.getInputObjectVersion());
        response.setOperationId(binding.getOperationId());
        RightHandMediaTask stored =
                response.getTaskId() == null ? null : mediaTaskMapper.selectById(response.getTaskId());
        boolean protectionPending = stored != null
                && (isMediaResultPending(stored) || CanvasImageEditTaskGuard.isProtectionPending(stored));
        response.setCanCancel(CanvasMediaTaskCancelPolicy.canUserCancel(
                stored, binding.getActorUserId(), viewerUserId, protectionPending));
        if (stored != null) response.setDispatchMode(stored.getDispatchMode());
        return response;
    }

    private CanvasObject requireNode(Long workspaceId, String objectId, Long expectedVersion) {
        CanvasObject object = canvasMapper.selectCanvasObject(workspaceId, objectId);
        if (object == null || object.getDeleted() == 1 || !"NODE".equals(object.getObjectType()))
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.14"));
        if (!Objects.equals(object.getObjectVersion(), expectedVersion))
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.15"));
        return object;
    }

    private void validateDuplicate(
            TaskBinding binding, CanvasObject object, Long userId, String mediaType, String requestHash) {
        if (!Objects.equals(binding.getActorUserId(), userId)
                || !Objects.equals(binding.getObjectId(), object.getObjectId())
                || !Objects.equals(binding.getInputObjectVersion(), object.getObjectVersion())
                || !Objects.equals(binding.getMediaType(), mediaType)
                || !Objects.equals(binding.getRequestHash(), requestHash)) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.45"));
        }
    }

    private RightHandMediaTask findTask(String callId) {
        if (callId == null || callId.isBlank()) return null;
        return mediaTaskMapper
                .selectList(new LambdaQueryWrapper<RightHandMediaTask>()
                        .eq(RightHandMediaTask::getIdempotencyKey, callId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
    }

    private void sanitize(
            MediaImageGenerateRequest request,
            Workspace workspace,
            Long userId,
            String callId,
            List<CanvasResource> resources) {
        rejectUntrustedOptions(request.getOptions());
        request.setReferenceImageUrl(null);
        List<String> images = resources.stream()
                .filter(r -> "IMAGE".equals(r.getMediaType()))
                .map(CanvasResource::getStorageUrl)
                .map(mediaUrlResolver::toFullUrl)
                .toList();
        if (resources.size() != images.size())
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.46"));
        if (!images.isEmpty()) {
            request.setReferenceImageUrl(images.get(0));
            Map<String, Object> options =
                    request.getOptions() == null ? new LinkedHashMap<>() : new LinkedHashMap<>(request.getOptions());
            options.put("referenceImages", images);
            request.setOptions(options);
        }
        request.setUserId(userId);
        request.setProjectId(workspace.getProjectId());
        request.setEpisodeId(0L);
        request.setRecordId(null);
        request.setCategory(null);
        request.setBizTaskId(null);
        request.setBizTaskType("canvas_node");
        request.setCallId(callId);
        request.setCallIdentity("canvas-image");
        request.setInvocationIdentity(callId);
        request.setBusinessFuncCode(null);
    }

    private void sanitize(
            MediaVideoGenerateRequest request,
            Workspace workspace,
            Long userId,
            String callId,
            List<CanvasResource> resources) {
        rejectUntrustedOptions(request.getOptions());
        request.setImageUrl(null);
        request.setReferenceAudios(null);
        request.setReferenceVideoRecordIds(null);
        request.setReferenceVideoResourceIds(null);
        request.setResolvedReferenceVideos(null);
        request.setBackgroundImageResourceId(null);
        List<CanvasResource> images =
                resources.stream().filter(r -> "IMAGE".equals(r.getMediaType())).toList();
        List<CanvasResource> videos =
                resources.stream().filter(r -> "VIDEO".equals(r.getMediaType())).toList();
        List<CanvasResource> audios =
                resources.stream().filter(r -> "AUDIO".equals(r.getMediaType())).toList();
        if (images.size() > 16)
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.47"));
        boolean firstFrame = !images.isEmpty()
                && !Set.of("video_edit", "video_extend", "reference_to_video")
                        .contains(Objects.toString(request.getCapabilityCode(), ""));
        if (firstFrame && images.size() > 1)
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.48"));
        if (firstFrame)
            request.setImageUrl(mediaUrlResolver.toFullUrl(images.get(0).getStorageUrl()));
        if (!images.isEmpty() && "portrait_combination".equals(request.getCapabilityCode())) {
            request.setBackgroundImageResourceId(images.get(0).getId());
        }
        for (CanvasResource resource : resources) {
            if ("IMAGE".equals(resource.getMediaType())
                    || "VIDEO".equals(resource.getMediaType())
                    || "AUDIO".equals(resource.getMediaType())) continue;
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.8"));
        }
        if (!videos.isEmpty() || !images.isEmpty() && !firstFrame) {
            Map<String, Object> trusted =
                    new java.util.LinkedHashMap<>(request.getOptions() == null ? Map.of() : request.getOptions());
            if (!images.isEmpty() && !firstFrame)
                trusted.put(
                        "referenceImages",
                        images.stream()
                                .map(resource -> mediaUrlResolver.toFullUrl(resource.getStorageUrl()))
                                .toList());
            if (!videos.isEmpty())
                trusted.put(
                        "referenceVideos",
                        videos.stream()
                                .map(resource -> mediaUrlResolver.toFullUrl(resource.getStorageUrl()))
                                .toList());
            request.setOptions(trusted);
        }
        if (!videos.isEmpty()) {
            request.setReferenceVideoResourceIds(
                    videos.stream().map(CanvasResource::getId).toList());
        }
        if (!audios.isEmpty()) {
            List<ReferenceAudioInput> referenceAudios = new java.util.ArrayList<>();
            for (int index = 0; index < audios.size(); index++) {
                CanvasResource resource = audios.get(index);
                ReferenceAudioInput audio = new ReferenceAudioInput();
                audio.setIndex(index + 1);
                audio.setName("canvas-resource-" + resource.getId());
                audio.setSourceType(ReferenceAudioInput.SOURCE_UPLOAD);
                audio.setReferenceAudioId(resource.getId());
                audio.setSampleUrl(mediaUrlResolver.toFullUrl(resource.getStorageUrl()));
                referenceAudios.add(audio);
            }
            request.setReferenceAudios(referenceAudios);
        }
        request.setUserId(userId);
        request.setProjectId(workspace.getProjectId());
        request.setWorkspaceId(workspace.getId());
        request.setEpisodeId(0L);
        request.setRecordId(null);
        request.setCategory(null);
        request.setBizTaskId(null);
        request.setBizTaskType("canvas_node");
        request.setParentTaskId(null);
        request.setCallId(callId);
        request.setCallIdentity("canvas-video");
        request.setInvocationIdentity(callId);
        request.setBusinessFuncCode("canvas.video.generate");
    }

    private void applyVideoTool(
            CanvasRequests.VideoTool tool,
            MediaVideoGenerateRequest request,
            Long workspaceId,
            List<CanvasResource> resources) {
        if (tool.getSourceResourceId() == null
                || tool.getSourceExpectedVersion() == null
                || tool.getSourceObjectId() == null
                || tool.getOperation() == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.49"));
        }
        CanvasResource source = resources.stream()
                .filter(item -> Objects.equals(item.getId(), tool.getSourceResourceId()))
                .findFirst()
                .orElseThrow(() -> new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.50")));
        if (!"VIDEO".equals(source.getMediaType()))
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.51"));
        CanvasObject sourceNode = canvasMapper.selectCanvasObject(workspaceId, tool.getSourceObjectId());
        if (sourceNode == null
                || !"NODE".equals(sourceNode.getObjectType())
                || !Objects.equals(sourceNode.getDeleted(), 0)
                || !Objects.equals(sourceNode.getObjectVersion(), tool.getSourceExpectedVersion())) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.52"));
        }
        com.alibaba.fastjson2.JSONObject content;
        try {
            content = JSON.parseObject(sourceNode.getContentJson());
        } catch (RuntimeException invalid) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.53"));
        }
        com.alibaba.fastjson2.JSONArray ids = content == null ? null : content.getJSONArray("resourceIds");
        boolean referencedInput = ids != null
                && ids.stream().anyMatch(id -> Objects.equals(String.valueOf(id), String.valueOf(source.getId())));
        Long selectedResourceId = canvasMapper.selectNodeCurrentResourceId(workspaceId, tool.getSourceObjectId());
        boolean selectedOutput = Objects.equals(selectedResourceId, source.getId());
        if (!referencedInput && !selectedOutput) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.54"));
        }
        VideoToolRoute route = videoToolRoute(tool.getOperation());
        if (request.getCapabilityCode() != null
                && !request.getCapabilityCode().isBlank()
                && !route.capabilityCode().equals(request.getCapabilityCode())) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.55"));
        }
        request.setBusinessFuncCode(route.funcCode());
        request.setCapabilityCode(route.capabilityCode());
        if ("ENHANCE".equals(tool.getOperation()) && "MiniMax-H3".equalsIgnoreCase(request.getModelName())) {
            var output = "MEDIA_RESULT".equals(source.getSourceType()) && source.getSourceId() != null
                    ? canvasMapper.selectMediaResultForNode(workspaceId, tool.getSourceObjectId(), source.getSourceId())
                    : null;
            Long sourceTaskId = output == null ? null : asLong(output.get("taskId"));
            if (sourceTaskId == null)
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.56"));
            Map<String, Object> options =
                    new LinkedHashMap<>(request.getOptions() == null ? Map.of() : request.getOptions());
            options.put("sourceTaskId", sourceTaskId.toString());
            request.setOptions(options);
        }
        if ("SUBTITLE_AUTO".equals(tool.getOperation()) || "SUBTITLE_REGION".equals(tool.getOperation())) {
            String expected = "SUBTITLE_AUTO".equals(tool.getOperation()) ? "AUTO" : "CUSTOM";
            Object actual =
                    request.getOptions() == null ? null : request.getOptions().get("eraseMode");
            if (actual != null && !expected.equals(actual))
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.57"));
            Map<String, Object> options =
                    new LinkedHashMap<>(request.getOptions() == null ? Map.of() : request.getOptions());
            options.put("eraseMode", expected);
            request.setOptions(options);
        }
    }

    private void prepareVideoToolCapability(CanvasRequests.VideoTool tool, MediaVideoGenerateRequest request) {
        VideoToolRoute route = videoToolRoute(tool.getOperation());
        if (request.getCapabilityCode() != null
                && !request.getCapabilityCode().isBlank()
                && !route.capabilityCode().equals(request.getCapabilityCode())) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.55"));
        }
        request.setCapabilityCode(route.capabilityCode());
    }

    private VideoToolRoute videoToolRoute(String operation) {
        return switch (operation) {
            case "ENHANCE" -> new VideoToolRoute("video_enhance", "video_enhance");
            case "DEPTH_CAPTURE" -> new VideoToolRoute("video_depth_map", "video_depth_map");
            case "SUBTITLE_AUTO", "SUBTITLE_REGION" ->
                new VideoToolRoute("video_subtitle_remove", "video_subtitle_remove");
            case "PORTRAIT_MASK" -> new VideoToolRoute("video_portrait_segmentation", "portrait_mask");
            case "PORTRAIT_FOREGROUND" -> new VideoToolRoute("video_portrait_segmentation", "portrait_foreground");
            case "PORTRAIT_COMBINATION" -> new VideoToolRoute("video_portrait_segmentation", "portrait_combination");
            case "VOICE_ONLY" -> new VideoToolRoute("audio_voice_separation", "voice_only");
            case "BACKGROUND_ONLY" -> new VideoToolRoute("audio_voice_separation", "background_only");
            case "VOICE_BACKGROUND" -> new VideoToolRoute("audio_voice_separation", "voice_background");
            case "RESHOOT" -> new VideoToolRoute("canvas.video.reshoot", "video_edit");
            case "CONTINUE" -> new VideoToolRoute("canvas.video.continue", "video_extend");
            case "SUBJECT_REMOVE", "SUBJECT_MODIFY", "SUBJECT_REPLACE" ->
                new VideoToolRoute("canvas.video.subject_edit", "video_edit");
            default ->
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_generation_service_impl.58"));
        };
    }

    private record VideoToolRoute(String funcCode, String capabilityCode) {}

    private static void rejectUntrustedOptions(Map<String, Object> options) {
        rejectUntrustedValue(options);
    }

    private static void rejectUntrustedValue(Object value) {
        if (value instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String key = Objects.toString(entry.getKey(), "");
                String normalized = key.toLowerCase();
                if (normalized.contains("url")
                        || normalized.contains("reference")
                        || normalized.contains("callback")
                        || normalized.contains("userid")
                        || normalized.contains("projectid")
                        || normalized.contains("priority")) {
                    throw new ServiceException(Messages.get(
                            "error.application_core.canvas.service.impl.canvas_generation_service_impl.59"));
                }
                rejectUntrustedValue(entry.getValue());
            }
        } else if (value instanceof Iterable<?> items) {
            for (Object item : items) rejectUntrustedValue(item);
        }
    }

    private static String requestHash(
            CanvasRequests.GenerationBase base, Object request, String mediaType, Long userId) {
        Map<String, Object> canonical = new LinkedHashMap<>();
        canonical.put("workspaceId", base.getWorkspaceId());
        canonical.put("objectId", base.getObjectId());
        canonical.put("expectedVersion", base.getExpectedVersion());
        canonical.put("actorUserId", userId);
        canonical.put("mediaType", mediaType);
        canonical.put("resourceIds", base.getResourceIds());
        canonical.put("request", request);
        if (base instanceof CanvasRequests.GenerateVideo video && video.getVideoTool() != null) {
            canonical.put("videoTool", video.getVideoTool());
        }
        if (base instanceof CanvasRequests.GenerateAudio audio
                && audio.getFuncCode() != null
                && !"canvas.audio.generate".equals(audio.getFuncCode())) {
            canonical.put("funcCode", audio.getFuncCode());
        }
        return sha256(JSON.toJSONString(canonical));
    }

    private static String normalizeActiveStatus(String status) {
        return Set.of("QUEUED", "PENDING", "PROCESSING").contains(status) ? status : "PENDING";
    }

    private static String publicStatus(String status) {
        return "WAIT_POLL".equals(status) || "WAIT_CALLBACK".equals(status) ? "PROCESSING" : status;
    }

    private Map<Long, RightHandMediaTask> loadTaskStates(List<Long> taskIds, boolean includeTextResult) {
        Map<Long, RightHandMediaTask> tasks = new LinkedHashMap<>();
        if (taskIds.isEmpty()) return tasks;
        LambdaQueryWrapper<RightHandMediaTask> query = new LambdaQueryWrapper<>();
        if (includeTextResult) {
            query.select(
                    RightHandMediaTask::getId,
                    RightHandMediaTask::getStatus,
                    RightHandMediaTask::getResultText,
                    RightHandMediaTask::getModelName,
                    RightHandMediaTask::getMediaType,
                    RightHandMediaTask::getOssUrl,
                    RightHandMediaTask::getRequestJson,
                    RightHandMediaTask::getErrorMessage,
                    RightHandMediaTask::getErrorDetailJson);
        } else {
            query.select(
                    RightHandMediaTask::getId,
                    RightHandMediaTask::getStatus,
                    RightHandMediaTask::getUserId,
                    RightHandMediaTask::getMediaType,
                    RightHandMediaTask::getProtocol,
                    RightHandMediaTask::getModelName,
                    RightHandMediaTask::getOssUrl,
                    RightHandMediaTask::getRequestJson,
                    RightHandMediaTask::getCreateTime,
                    RightHandMediaTask::getUpstreamAcceptTime,
                    RightHandMediaTask::getDispatchMode,
                    RightHandMediaTask::getBizTaskType,
                    RightHandMediaTask::getProviderTaskId);
        }
        query.in(RightHandMediaTask::getId, taskIds);
        for (RightHandMediaTask task : mediaTaskMapper.selectList(query)) tasks.put(task.getId(), task);
        return tasks;
    }

    private static TaskErrorResult taskError(RightHandMediaTask task) {
        if (task == null || (isBlank(task.getErrorMessage()) && isBlank(task.getErrorDetailJson()))) return null;
        return TaskErrorSnapshot.fromTask(task);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String firstNonBlank(String first, String second) {
        return first != null && !first.isBlank() ? first : second;
    }

    private static String sha256(String value) {
        try {
            return java.util.HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private TransactionTemplate tx() {
        return new TransactionTemplate(transactionManager);
    }

    private static void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else action.run();
    }
}
