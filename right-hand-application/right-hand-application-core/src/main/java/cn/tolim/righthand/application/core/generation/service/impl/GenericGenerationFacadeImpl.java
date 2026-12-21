package cn.tolim.righthand.application.core.generation.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.CanvasObject;
import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.TaskBinding;
import cn.tolim.righthand.application.core.canvas.mapper.CanvasMapper;
import cn.tolim.righthand.application.core.canvas.service.CanvasPlainText;
import cn.tolim.righthand.application.core.generation.dto.GenerationRequests;
import cn.tolim.righthand.application.core.generation.service.GenerationConversationStore;
import cn.tolim.righthand.application.core.generation.service.GenerationConversationStore.SessionState;
import cn.tolim.righthand.application.core.generation.service.GenerationConversationStore.StoredMessage;
import cn.tolim.righthand.application.core.generation.service.GenerationConversationStore.StoredPart;
import cn.tolim.righthand.application.core.generation.service.GenerationConversationStore.Turn;
import cn.tolim.righthand.application.core.generation.service.GenerationInvocationContext;
import cn.tolim.righthand.application.core.generation.service.GenerationResourceResolver;
import cn.tolim.righthand.application.core.generation.service.GenerationResourceResolver.ResolvedMessages;
import cn.tolim.righthand.application.core.generation.service.GenerationResourceResolver.ResolvedResource;
import cn.tolim.righthand.application.core.generation.service.GenerationStreamSink;
import cn.tolim.righthand.application.core.generation.service.GenerationTargetBindingService;
import cn.tolim.righthand.application.core.generation.service.IGenericGenerationFacade;
import cn.tolim.righthand.application.core.generation.vo.GenerationHistoryResponse;
import cn.tolim.righthand.application.core.generation.vo.GenerationResponse;
import cn.tolim.righthand.application.core.generation.vo.GenerationSessionPage;
import cn.tolim.righthand.application.core.generation.vo.GenerationTaskView;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTaskResponse;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.StructuredOutputSupport;
import cn.tolim.righthand.application.core.media.service.IMediaGenerationService;
import cn.tolim.righthand.application.core.media.service.MediaBillingQuoteService;
import cn.tolim.righthand.application.core.media.service.MediaTextStreamSink;
import cn.tolim.righthand.application.core.project.service.ProjectStyleSnapshotService;
import cn.tolim.righthand.communal.integration.json.JsonSafeId;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class GenericGenerationFacadeImpl implements IGenericGenerationFacade {
    private static final String BIZ_TYPE = "GENERIC_GENERATION";
    private static final String IMAGE_DESCRIBE_FUNC = "canvas.text.image_describe";
    private static final ObjectMapper FINGERPRINT_MAPPER = new ObjectMapper()
            .configure(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY, true)
            .configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);
    private final IMediaGenerationService mediaGenerationService;
    private final MediaBillingQuoteService mediaBillingQuoteService;
    private final GenerationResourceResolver resourceResolver;
    private final cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver mediaUrlResolver;
    private final GenerationConversationStore conversationStore;
    private final GenerationTargetBindingService targetBindingService;
    private final CanvasMapper canvasMapper;
    private final RedissonClient redissonClient;
    private final ProjectStyleSnapshotService styleSnapshotService;

    @Override
    public GenerationResponse generateText(GenerationRequests.Text request, GenerationInvocationContext context) {
        return text(request, context, false);
    }

    @Override
    public GenerationResponse submitText(GenerationRequests.Text request, GenerationInvocationContext context) {
        return text(request, context, true);
    }

    @Override
    public BillingQuoteVO quoteText(GenerationRequests.Text request, GenerationInvocationContext context) {
        requireQuoteRequest(request);
        validateTextBusiness(request, true);
        GenerationInvocationContext trusted = quoteContext(request, requireContext(context), "TEXT");
        Long projectId = resourceResolver.resolveProjectScope(
                request.getWorkspaceId(), request.getProjectId(), request.getEpisodeId(), trusted.getUserId());
        SessionState session = conversationStore.preview(
                request.getSession(), trusted.getUserId(), request.getWorkspaceId(), projectId, request.getEpisodeId());
        TextInvocation invocation = textRequest(
                request,
                trusted,
                false,
                session.history(),
                session.workspaceId(),
                session.projectId(),
                session.episodeId(),
                true);
        validateConversationTurn(session, invocation.currentMessages());
        return mediaBillingQuoteService.quoteText("MEDIA_TEXT", invocation.request(), 1);
    }

    private GenerationResponse text(
            GenerationRequests.Text request, GenerationInvocationContext context, boolean deferred) {
        validateTextBusiness(request, false);
        GenerationInvocationContext trusted = canvasContext(request, requireContext(context), "TEXT");
        return withSessionLock(request, trusted, "TEXT", () -> generateTextLocked(request, trusted, deferred));
    }

    private GenerationResponse generateTextLocked(
            GenerationRequests.Text request, GenerationInvocationContext trusted, boolean deferred) {
        Long projectId = resourceResolver.resolveProjectScope(
                request.getWorkspaceId(), request.getProjectId(), request.getEpisodeId(), trusted.getUserId());
        SessionState session = conversationStore.open(
                request.getSession(),
                trusted.getUserId(),
                request.getWorkspaceId(),
                projectId,
                request.getEpisodeId(),
                createKey("TEXT", request.getClientRequestId()),
                nodeObjectId(request));
        projectId = session.projectId();
        String requestHash = requestHash("TEXT", request, trusted, session);
        GenerationResponse existing = existing(session, request, requestHash, trusted.getUserId());
        if (existing != null) return normalizeCanvasResponse(existing, request);
        requireSessionIdle(session);
        TextInvocation invocation = textRequest(
                request,
                trusted,
                false,
                session.history(),
                session.workspaceId(),
                projectId,
                session.episodeId(),
                false);
        validateConversationTurn(session, invocation.currentMessages());
        MediaTaskResponse task = submitNodeGeneration(
                request,
                trusted,
                "TEXT",
                requestHash,
                () -> deferred
                        ? mediaGenerationService.submitText(invocation.request())
                        : mediaGenerationService.generateText(invocation.request()));
        Turn turn = conversationStore.record(
                session, request.getClientRequestId(), requestHash, invocation.currentMessages(), "TEXT", task);
        refreshConversationTask(session, task);
        return normalizeCanvasResponse(response(task, session.sessionId(), turn.assistantMessageId()), request);
    }

    @Override
    public void generateTextStream(
            GenerationRequests.Text request, GenerationInvocationContext context, GenerationStreamSink sink) {
        validateTextBusiness(request, false);
        GenerationInvocationContext trusted = canvasContext(request, requireContext(context), "TEXT");
        withSessionLock(request, trusted, "TEXT", () -> {
            generateTextStreamLocked(request, trusted, sink);
            return null;
        });
    }

    private void generateTextStreamLocked(
            GenerationRequests.Text request, GenerationInvocationContext trusted, GenerationStreamSink sink) {
        Long projectId = resourceResolver.resolveProjectScope(
                request.getWorkspaceId(), request.getProjectId(), request.getEpisodeId(), trusted.getUserId());
        SessionState session = conversationStore.open(
                request.getSession(),
                trusted.getUserId(),
                request.getWorkspaceId(),
                projectId,
                request.getEpisodeId(),
                createKey("TEXT", request.getClientRequestId()),
                nodeObjectId(request));
        projectId = session.projectId();
        String requestHash = requestHash("TEXT", request, trusted, session);
        GenerationConversationStore.ExistingTurn existing =
                conversationStore.findExisting(session, request.getClientRequestId(), requestHash);
        if (existing != null) {
            emitExisting(existing, session, sink, request);
            return;
        }
        requireSessionIdle(session);
        TextInvocation invocation = textRequest(
                request,
                trusted,
                true,
                session.history(),
                session.workspaceId(),
                projectId,
                session.episodeId(),
                false);
        validateConversationTurn(session, invocation.currentMessages());
        AtomicLong preparedTaskId = new AtomicLong();
        GenerationTargetBindingService.StreamStarter streamStarter =
                binder -> mediaGenerationService.generateTextStream(invocation.request(), new MediaTextStreamSink() {
                    @Override
                    public void onTaskPrepared(long taskId) {
                        preparedTaskId.set(taskId);
                        MediaTaskResponse prepared = mediaGenerationService.queryTaskLocal(taskId);
                        if (prepared == null) {
                            prepared = MediaTaskResponse.builder()
                                    .taskId(taskId)
                                    .mediaType("TEXT")
                                    .status("PROCESSING")
                                    .modelName(request.getModelName())
                                    .build();
                        }
                        binder.accept(prepared);
                        Turn turn = conversationStore.record(
                                session,
                                request.getClientRequestId(),
                                requestHash,
                                invocation.currentMessages(),
                                "TEXT",
                                prepared);
                        sink.onPrepared(taskId, session.sessionId(), turn.assistantMessageId());
                    }

                    @Override
                    public void onDetached(long taskId) {
                        sink.onDetached(taskId);
                    }

                    @Override
                    public void onDelta(String content) {
                        sink.onDelta(content);
                    }

                    @Override
                    public void onPublicReasoningSummaryDelta(String content) {
                        sink.onPublicReasoningSummaryDelta(content);
                    }

                    @Override
                    public void onDone(String fullText, String truncatedRawSnapshot) {
                        String complete = request.getCanvasNode() == null
                                ? fullText
                                : CanvasPlainText.normalize(
                                        fullText == null ? "" : fullText, request.getResultFormat());
                        conversationStore.complete(preparedTaskId.get(), complete, null);
                        sink.onDone(complete);
                    }

                    @Override
                    public void onFailed(String userMessage) {
                        conversationStore.complete(preparedTaskId.get(), null, userMessage);
                        sink.onFailed(userMessage);
                    }
                });
        if (request.getCanvasNode() == null) {
            streamStarter.start(ignored -> {});
            return;
        }
        MediaTaskResponse recovered = targetBindingService.streamNode(
                request, trusted.getUserId(), "TEXT", requestHash, trusted.getCallId(), streamStarter);
        if (recovered == null) return;
        preparedTaskId.set(recovered.getTaskId());
        Turn turn = conversationStore.record(
                session, request.getClientRequestId(), requestHash, invocation.currentMessages(), "TEXT", recovered);
        sink.onPrepared(recovered.getTaskId(), session.sessionId(), turn.assistantMessageId());
        emitTask(recovered, sink, request);
    }

    @Override
    public GenerationResponse generateImage(GenerationRequests.Image request, GenerationInvocationContext context) {
        return image(request, context, false);
    }

    @Override
    public GenerationResponse submitImage(GenerationRequests.Image request, GenerationInvocationContext context) {
        return image(request, context, true);
    }

    @Override
    public BillingQuoteVO quoteImage(GenerationRequests.Image request, GenerationInvocationContext context) {
        requireQuoteRequest(request);
        GenerationInvocationContext trusted = quoteContext(request, requireContext(context), "IMAGE");
        Long projectId = resourceResolver.resolveProjectScope(
                request.getWorkspaceId(), request.getProjectId(), request.getEpisodeId(), trusted.getUserId());
        MediaImageGenerateRequest mediaRequest =
                imageRequest(request, trusted, request.getWorkspaceId(), projectId, request.getEpisodeId());
        return mediaBillingQuoteService.quoteImage("MEDIA_IMAGE", mediaRequest, 1);
    }

    private GenerationResponse image(
            GenerationRequests.Image request, GenerationInvocationContext context, boolean deferred) {
        GenerationInvocationContext trusted = canvasContext(request, requireContext(context), "IMAGE");
        return withSessionLock(request, trusted, "IMAGE", () -> generateImageLocked(request, trusted, deferred));
    }

    private GenerationResponse generateImageLocked(
            GenerationRequests.Image request, GenerationInvocationContext trusted, boolean deferred) {
        Long projectId = resourceResolver.resolveProjectScope(
                request.getWorkspaceId(), request.getProjectId(), request.getEpisodeId(), trusted.getUserId());
        SessionState session = conversationStore.open(
                request.getSession(),
                trusted.getUserId(),
                request.getWorkspaceId(),
                projectId,
                request.getEpisodeId(),
                createKey("IMAGE", request.getClientRequestId()),
                nodeObjectId(request));
        projectId = session.projectId();
        String requestHash = requestHash("IMAGE", request, trusted, session);
        GenerationResponse existing = existing(session, request, requestHash, trusted.getUserId());
        if (existing != null) return existing;
        requireSessionIdle(session);
        List<ResolvedResource> resources =
                resourceResolver.resolve(session.workspaceId(), request.getReferences(), trusted.getUserId());
        List<ResolvedResource> storedResources = new ArrayList<>(resources);
        MediaImageGenerateRequest mediaRequest = imageRequest(
                request, trusted, session.workspaceId(), projectId, session.episodeId(), resources, storedResources);
        String conversationPrompt = request.getImageEdit() == null ? request.getPrompt() : mediaRequest.getPrompt();
        validateConversationTurn(session, List.of(storedPrompt(conversationPrompt, storedResources)));
        MediaTaskResponse task = submitNodeGeneration(
                request,
                trusted,
                "IMAGE",
                requestHash,
                () -> deferred
                        ? mediaGenerationService.submitImage(mediaRequest)
                        : mediaGenerationService.generateImage(mediaRequest));
        Turn turn = conversationStore.record(
                session,
                request.getClientRequestId(),
                requestHash,
                List.of(storedPrompt(conversationPrompt, storedResources)),
                "IMAGE",
                task);
        refreshConversationTask(session, task);
        return response(task, session.sessionId(), turn.assistantMessageId());
    }

    private MediaImageGenerateRequest imageRequest(
            GenerationRequests.Image request,
            GenerationInvocationContext trusted,
            Long workspaceId,
            Long projectId,
            Long episodeId) {
        List<ResolvedResource> resources =
                resourceResolver.resolve(workspaceId, request.getReferences(), trusted.getUserId());
        return imageRequest(request, trusted, workspaceId, projectId, episodeId, resources, null);
    }

    private MediaImageGenerateRequest imageRequest(
            GenerationRequests.Image request,
            GenerationInvocationContext trusted,
            Long workspaceId,
            Long projectId,
            Long episodeId,
            List<ResolvedResource> resources,
            List<ResolvedResource> storedResources) {
        MediaImageGenerateRequest target = new MediaImageGenerateRequest();
        common(request, trusted, target, projectId, episodeId);
        target.setPrompt(mediaPrompt(
                request.getPrompt(), resources, workspaceId, request.getNodeReferences(), trusted.getUserId()));
        target.setNegativePrompt(request.getNegativePrompt());
        target.setSize(request.getSize());
        target.setExpectedImageCount(request.getExpectedImageCount());
        Map<String, Object> options = resourceResolver.sanitizeParameters(request.getParameters());
        List<String> images = urls(resources, "IMAGE", null);
        rejectNonImage(resources);
        Map<String, cn.tolim.righthand.application.core.media.dto.AuthorizedImageAssetSnapshot> authorizedImages =
                GenerationResourceResolver.authorizedImageSnapshots(resources);
        if (!authorizedImages.isEmpty()) target.setAuthorizedReferenceImages(authorizedImages);
        if (resources.size() == 1) {
            target.setAuthorizedReferenceImage(
                    authorizedImages.get(resources.get(0).url()));
        }
        if (CollectionUtil.isNotEmpty(images)) options.put("referenceImages", images);
        target.setOptions(options);
        ResolvedResource editSource = applyImageEdit(request, trusted.getUserId(), workspaceId, target);
        if (storedResources != null && editSource != null) storedResources.add(editSource);
        return target;
    }

    private ResolvedResource applyImageEdit(
            GenerationRequests.Image request, Long userId, Long workspaceId, MediaImageGenerateRequest target) {
        GenerationRequests.ImageEdit edit = request.getImageEdit();
        if (edit == null) {
            if (isImageEditFunction(request.getFuncCode())) {
                throw new ServiceException(Messages.get(
                        "error.application_core.generation.service.impl.generic_generation_facade_impl.1"));
            }
            return null;
        }
        if (StrUtil.isBlank(edit.getOperation())
                || edit.getSourceResourceId() == null
                || edit.getSourceResourceId() <= 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.2"));
        }
        rejectImageEditProviderOverrides(request.getParameters());
        String operation = edit.getOperation().trim().toUpperCase(java.util.Locale.ROOT);
        boolean hasMask = edit.getMaskResourceId() != null;
        if (hasMask && edit.getMaskResourceId() <= 0)
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.3"));
        boolean structuredEdit = Set.of("TOUCH_EDIT", "EMOTION", "PORTRAIT_TEXTURE", "MULTI_VIEW", "STYLE_APPLY")
                .contains(operation);
        if (hasMask
                && ("EXPAND".equals(operation)
                        || "RELIGHT".equals(operation)
                        || "LAYER_SPLIT".equals(operation)
                        || structuredEdit)) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.4"));
        }
        if (("ERASE".equals(operation)
                        || "EXPAND".equals(operation)
                        || "LAYER_SPLIT".equals(operation)
                        || structuredEdit)
                && CollectionUtil.isNotEmpty(request.getReferences())) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.5"));
        }
        String capabilityCode = switch (operation) {
            case "REDRAW" -> hasMask ? "image_inpainting" : "image_edit";
            case "ERASE" -> "image_inpainting";
            case "EXPAND" -> "image_outpainting";
            case "RELIGHT" -> "image_edit";
            case "LAYER_SPLIT" -> "image_layer_decomposition";
            case "TOUCH_EDIT", "EMOTION", "PORTRAIT_TEXTURE", "MULTI_VIEW", "STYLE_APPLY" -> "image_edit";
            default ->
                throw new ServiceException(Messages.get(
                        "error.application_core.generation.service.impl.generic_generation_facade_impl.6"));
        };
        String funcCode = switch (operation) {
            case "REDRAW" -> "canvas.image.redraw";
            case "ERASE" -> "canvas.image.erase";
            case "EXPAND" -> "canvas.image.expand";
            case "RELIGHT" -> "canvas.image.relight";
            case "LAYER_SPLIT" -> "canvas.image.layer_split";
            case "TOUCH_EDIT" -> "canvas.image.touch_edit";
            case "EMOTION" -> "canvas.image.emotion";
            case "PORTRAIT_TEXTURE" -> "canvas.image.portrait_texture";
            case "MULTI_VIEW" -> "canvas.image.multi_view";
            case "STYLE_APPLY" -> "canvas.image.style_apply";
            default ->
                throw new ServiceException(Messages.get(
                        "error.application_core.generation.service.impl.generic_generation_facade_impl.6"));
        };
        if (StrUtil.isNotBlank(request.getCapabilityCode()) && !capabilityCode.equals(request.getCapabilityCode())) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.7"));
        }
        if (StrUtil.isNotBlank(request.getFuncCode()) && !funcCode.equals(request.getFuncCode())) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.8"));
        }
        if (("ERASE".equals(operation) || hasMask)
                && (edit.getMaskResourceId() == null || StrUtil.isBlank(edit.getMaskEncoding()))) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.9"));
        }
        if (hasMask
                && !Set.of("BLACK_WHITE", "ALPHA")
                        .contains(edit.getMaskEncoding().trim().toUpperCase(java.util.Locale.ROOT))) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.10"));
        }
        if (!hasMask && StrUtil.isNotBlank(edit.getMaskEncoding())) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.11"));
        }
        GenerationResourceResolver.ResolvedResource source =
                resourceResolver.resolveImage(workspaceId, edit.getSourceResourceId(), "SOURCE", userId);
        if ("LAYER_SPLIT".equals(operation) || structuredEdit) {
            requireLayerSourceNode(workspaceId, edit);
        }
        if ("LAYER_SPLIT".equals(operation)) {
            boolean seedream55 =
                    cn.tolim.righthand.application.core.media.util.Seedream55.matches(target.getModelName());
            Set<String> supported = seedream55 ? Set.of("textRecognition", "output_format", "watermark") : Set.of();
            if (StrUtil.isNotBlank(request.getNegativePrompt())
                    || !supported.containsAll(target.getOptions().keySet())) {
                throw new ServiceException(Messages.get(
                        "error.application_core.generation.service.impl.generic_generation_facade_impl.12"));
            }
            if (!seedream55 && request.getExpectedImageCount() != null && request.getExpectedImageCount() != 17) {
                throw new ServiceException(Messages.get(
                        "error.application_core.generation.service.impl.generic_generation_facade_impl.13"));
            }
            target.setExpectedImageCount(
                    seedream55 ? cn.tolim.righthand.application.core.media.util.Seedream55.layerCount(target) : 17);
            if (StrUtil.isBlank(target.getSize())) target.setSize(seedream55 ? "auto" : "1.5K");
        }
        target.setReferenceImageUrl(source.url());
        target.setAuthorizedReferenceImage(source.authorizedImageSnapshot());
        target.setCapabilityCode(capabilityCode);
        target.setBusinessFuncCode(funcCode);
        if (hasMask) {
            if (Objects.equals(edit.getSourceResourceId(), edit.getMaskResourceId())) {
                throw new ServiceException(Messages.get(
                        "error.application_core.generation.service.impl.generic_generation_facade_impl.14"));
            }
            GenerationResourceResolver.ResolvedResource mask =
                    resourceResolver.resolveImage(workspaceId, edit.getMaskResourceId(), "MASK", userId);
            target.setMaskImageUrl(mask.url());
            target.setAuthorizedMaskImage(mask.authorizedImageSnapshot());
            target.setMaskEncoding(edit.getMaskEncoding().trim().toUpperCase(java.util.Locale.ROOT));
        }
        if ("EXPAND".equals(operation)) {
            if (edit.getExpand() == null)
                throw new ServiceException(Messages.get(
                        "error.application_core.generation.service.impl.generic_generation_facade_impl.15"));
            validateExpand(edit.getExpand());
            target.setTargetWidth(edit.getExpand().getTargetWidth());
            target.setTargetHeight(edit.getExpand().getTargetHeight());
            target.setSourceX(edit.getExpand().getSourceX());
            target.setSourceY(edit.getExpand().getSourceY());
            applyExpandOutputSize(target);
        } else if (edit.getExpand() != null) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.16"));
        }
        if ("RELIGHT".equals(operation)) {
            if (edit.getLighting() == null)
                throw new ServiceException(Messages.get(
                        "error.application_core.generation.service.impl.generic_generation_facade_impl.17"));
            validateLighting(edit.getLighting());
            applyLighting(edit.getLighting(), target);
        } else if (edit.getLighting() != null) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.18"));
        }
        if ("ERASE".equals(operation) && StrUtil.isBlank(request.getPrompt())) {
            target.setPrompt("移除蒙版选区中的物体，并根据周围内容自然补全背景");
        }
        if (structuredEdit) applyStructuredImageEdit(operation, edit, target.getPrompt(), userId, target);
        else if (edit.getSelections() != null
                || edit.getFaces() != null
                || edit.getPortrait() != null
                || edit.getCamera() != null
                || edit.getStyle() != null) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.19"));
        }
        return source;
    }

    private void applyStructuredImageEdit(
            String operation,
            GenerationRequests.ImageEdit edit,
            String userPrompt,
            Long userId,
            MediaImageGenerateRequest target) {
        if (edit.getExpand() != null
                || edit.getLighting() != null
                || StrUtil.isNotBlank(edit.getMaskEncoding())
                || (edit.getSelections() != null && !"TOUCH_EDIT".equals(operation))
                || (edit.getFaces() != null && !"EMOTION".equals(operation))
                || (edit.getPortrait() != null && !"PORTRAIT_TEXTURE".equals(operation))
                || (edit.getCamera() != null && !"MULTI_VIEW".equals(operation))
                || (edit.getStyle() != null && !"STYLE_APPLY".equals(operation))) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.19"));
        }
        String instruction;
        switch (operation) {
            case "TOUCH_EDIT" -> {
                if (CollectionUtil.isEmpty(edit.getSelections())
                        || edit.getSelections().size() > 8)
                    throw new ServiceException(Messages.get(
                            "error.application_core.generation.service.impl.generic_generation_facade_impl.20"));
                List<String> parts = new ArrayList<>();
                int index = 0;
                for (GenerationRequests.ImageRegion region : edit.getSelections()) {
                    validateRegion(region);
                    if (StrUtil.isBlank(region.getInstruction()))
                        throw new ServiceException(Messages.get(
                                "error.application_core.generation.service.impl.generic_generation_facade_impl.21"));
                    if (region.getInstruction().length() > 2000)
                        throw new ServiceException(Messages.get(
                                "error.application_core.generation.service.impl.generic_generation_facade_impl.22"));
                    parts.add("区域" + (++index) + "（原图归一化坐标" + regionText(region) + "）："
                            + region.getInstruction().trim());
                }
                instruction = "按所选区域依次编辑图片；其他区域和人物身份尽量保持一致。" + String.join("；", parts);
            }
            case "EMOTION" -> {
                if (CollectionUtil.isEmpty(edit.getFaces()) || edit.getFaces().size() > 8)
                    throw new ServiceException(Messages.get(
                            "error.application_core.generation.service.impl.generic_generation_facade_impl.23"));
                List<String> parts = new ArrayList<>();
                int index = 0;
                for (GenerationRequests.FaceExpression face : edit.getFaces()) {
                    if (face == null || face.getRegion() == null || StrUtil.isBlank(face.getExpression()))
                        throw new ServiceException(Messages.get(
                                "error.application_core.generation.service.impl.generic_generation_facade_impl.24"));
                    if (face.getExpression().length() > 80)
                        throw new ServiceException(Messages.get(
                                "error.application_core.generation.service.impl.generic_generation_facade_impl.25"));
                    validateRegion(face.getRegion());
                    parts.add("人脸" + (++index) + "（原图归一化坐标" + regionText(face.getRegion()) + "）调整为"
                            + face.getExpression().trim());
                }
                instruction = "只调整指定人脸的表情，尽量保持人物身份与画面其他内容。" + String.join("；", parts);
            }
            case "PORTRAIT_TEXTURE" -> {
                GenerationRequests.PortraitTexture portrait = edit.getPortrait();
                if (portrait == null
                        || (portrait.getSkinTexture() == null
                                && portrait.getSurfaceTexture() == null
                                && portrait.getSharpness() == null))
                    throw new ServiceException(Messages.get(
                            "error.application_core.generation.service.impl.generic_generation_facade_impl.26"));
                requireRange(
                        portrait.getSkinTexture(),
                        -100,
                        100,
                        Messages.get(
                                "error.application_core.generation.service.impl.generic_generation_facade_impl.56"));
                requireRange(
                        portrait.getSurfaceTexture(),
                        -100,
                        100,
                        Messages.get(
                                "error.application_core.generation.service.impl.generic_generation_facade_impl.57"));
                requireRange(
                        portrait.getSharpness(),
                        -100,
                        100,
                        Messages.get(
                                "error.application_core.generation.service.impl.generic_generation_facade_impl.58"));
                instruction = "调整人像质感，尽量保持人物身份和画面构图；肤质="
                        + Objects.toString(portrait.getSkinTexture(), "保持") + "，表面纹理="
                        + Objects.toString(portrait.getSurfaceTexture(), "保持") + "，清晰度="
                        + Objects.toString(portrait.getSharpness(), "保持") + "。数值范围为-100至100，0表示中性。";
            }
            case "MULTI_VIEW" -> {
                GenerationRequests.Camera camera = edit.getCamera();
                if (camera == null
                        || camera.getYaw() == null
                        || camera.getPitch() == null
                        || camera.getFraming() == null
                        || !Set.of("WIDE", "MEDIUM", "CLOSE").contains(camera.getFraming()))
                    throw new ServiceException(Messages.get(
                            "error.application_core.generation.service.impl.generic_generation_facade_impl.27"));
                requireRange(
                        camera.getYaw(),
                        0,
                        359,
                        Messages.get(
                                "error.application_core.generation.service.impl.generic_generation_facade_impl.59"));
                requireRange(
                        camera.getPitch(),
                        -90,
                        90,
                        Messages.get(
                                "error.application_core.generation.service.impl.generic_generation_facade_impl.60"));
                String framing = switch (camera.getFraming()) {
                    case "WIDE" -> "远景";
                    case "MEDIUM" -> "中景";
                    default -> "近景";
                };
                instruction = "基于原图生成一个新机位画面，水平旋转" + camera.getYaw() + "度，垂直角" + camera.getPitch() + "度，景别为" + framing
                        + "；尽量保持主体身份和场景一致。";
            }
            case "STYLE_APPLY" -> {
                GenerationRequests.Style style = edit.getStyle();
                if (style == null
                        || style.getStyleAssetId() == null
                        || style.getStyleAssetId() <= 0
                        || StrUtil.isBlank(style.getStyleSource()))
                    throw new ServiceException(Messages.get(
                            "error.application_core.generation.service.impl.generic_generation_facade_impl.28"));
                var resolved = styleSnapshotService.resolve(style.getStyleSource(), style.getStyleAssetId(), userId);
                instruction = "将原图转换为所选风格，尽量保持主体与构图。风格：" + resolved.styleName() + "。风格描述：" + resolved.publicPrompt();
            }
            default ->
                throw new ServiceException(Messages.get(
                        "error.application_core.generation.service.impl.generic_generation_facade_impl.6"));
        }
        String combined = StrUtil.isBlank(userPrompt) ? instruction : instruction + "\n补充要求：" + userPrompt.trim();
        if (combined.length() > 100000)
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.29"));
        target.setPrompt(combined);
    }

    private void validateRegion(GenerationRequests.ImageRegion region) {
        if (region == null
                || region.getX() == null
                || region.getY() == null
                || region.getWidth() == null
                || region.getHeight() == null
                || !Double.isFinite(region.getX())
                || !Double.isFinite(region.getY())
                || !Double.isFinite(region.getWidth())
                || !Double.isFinite(region.getHeight())
                || region.getX() < 0
                || region.getY() < 0
                || region.getWidth() <= 0
                || region.getHeight() <= 0
                || region.getX() + region.getWidth() > 1
                || region.getY() + region.getHeight() > 1) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.30"));
        }
    }

    private String regionText(GenerationRequests.ImageRegion region) {
        return "x=" + region.getX() + ",y=" + region.getY() + ",宽=" + region.getWidth() + ",高=" + region.getHeight();
    }

    private void requireLayerSourceNode(Long workspaceId, GenerationRequests.ImageEdit edit) {
        if (StrUtil.isBlank(edit.getSourceObjectId()) || edit.getSourceExpectedVersion() == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.31"));
        }
        CanvasObject sourceNode = canvasMapper.selectCanvasObject(workspaceId, edit.getSourceObjectId());
        if (sourceNode == null
                || !"NODE".equals(sourceNode.getObjectType())
                || !Objects.equals(sourceNode.getDeleted(), 0)
                || !Objects.equals(sourceNode.getObjectVersion(), edit.getSourceExpectedVersion())) {
            throw new ServiceException(Messages.get(
                    "error.application_core.canvas.service.impl.canvas_image_layer_merge_service_impl.10"));
        }
        com.alibaba.fastjson2.JSONObject content;
        try {
            content = com.alibaba.fastjson2.JSON.parseObject(sourceNode.getContentJson());
        } catch (RuntimeException invalid) {
            throw new ServiceException(Messages.get(
                    "error.application_core.canvas.service.impl.canvas_image_layer_merge_service_impl.11"));
        }
        com.alibaba.fastjson2.JSONArray resourceIds = content == null ? null : content.getJSONArray("resourceIds");
        if (resourceIds == null
                || resourceIds.stream()
                        .noneMatch(
                                id -> Objects.equals(String.valueOf(id), String.valueOf(edit.getSourceResourceId())))) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.32"));
        }
    }

    private void validateExpand(GenerationRequests.Expand expand) {
        if (expand.getTargetWidth() == null
                || expand.getTargetWidth() <= 0
                || expand.getTargetHeight() == null
                || expand.getTargetHeight() <= 0
                || expand.getSourceX() == null
                || expand.getSourceX() < 0
                || expand.getSourceY() == null
                || expand.getSourceY() < 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.33"));
        }
    }

    private void validateLighting(GenerationRequests.Lighting lighting) {
        requireRange(
                lighting.getBrightness(),
                -100,
                100,
                Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.61"));
        requireRange(
                lighting.getColorTemperature(),
                1000,
                20000,
                Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.62"));
        requireRange(
                lighting.getKeyLightAzimuth(),
                0,
                359,
                Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.63"));
        requireRange(
                lighting.getKeyLightElevation(),
                -90,
                90,
                Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.64"));
        requireRange(
                lighting.getRimLightAzimuth(),
                0,
                359,
                Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.65"));
        requireRange(
                lighting.getRimLightElevation(),
                -90,
                90,
                Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.66"));
    }

    private void requireRange(Integer value, int min, int max, String label) {
        if (value != null && (value < min || value > max)) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.34"));
        }
    }

    private boolean isImageEditFunction(String funcCode) {
        return Set.of(
                        "canvas.image.redraw",
                        "canvas.image.erase",
                        "canvas.image.expand",
                        "canvas.image.relight",
                        "canvas.image.layer_split",
                        "canvas.image.touch_edit",
                        "canvas.image.emotion",
                        "canvas.image.portrait_texture",
                        "canvas.image.multi_view",
                        "canvas.image.style_apply")
                .contains(StrUtil.blankToDefault(funcCode, ""));
    }

    private void rejectImageEditProviderOverrides(Object value) {
        if (value instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String key = Objects.toString(entry.getKey(), "")
                        .toLowerCase(java.util.Locale.ROOT)
                        .replace("-", "_");
                if (Set.of("function", "base_image_url", "mask_image_url", "image_url", "images")
                        .contains(key)) {
                    throw new ServiceException(Messages.get(
                            "error.application_core.generation.service.impl.generic_generation_facade_impl.35"));
                }
                rejectImageEditProviderOverrides(entry.getValue());
            }
        } else if (value instanceof java.util.Collection<?> collection) {
            for (Object item : collection) rejectImageEditProviderOverrides(item);
        }
    }

    private void applyExpandOutputSize(MediaImageGenerateRequest target) {
        String expected = target.getTargetWidth() + "x" + target.getTargetHeight();
        if (StrUtil.isNotBlank(target.getSize()) && !expected.equals(normalizeDimensions(target.getSize()))) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.36"));
        }
        Map<String, Object> options = target.getOptions();
        if (options != null) {
            Object optionSize = options.get("size");
            if (optionSize != null && !expected.equals(normalizeDimensions(String.valueOf(optionSize)))) {
                throw new ServiceException(Messages.get(
                        "error.application_core.generation.service.impl.generic_generation_facade_impl.36"));
            }
            Object ratio =
                    options.containsKey("aspectRatio") ? options.get("aspectRatio") : options.get("aspect_ratio");
            if (ratio != null
                    && !matchesRatio(target.getTargetWidth(), target.getTargetHeight(), String.valueOf(ratio))) {
                throw new ServiceException(Messages.get(
                        "error.application_core.generation.service.impl.generic_generation_facade_impl.37"));
            }
        }
    }

    private String normalizeDimensions(String value) {
        if (StrUtil.isBlank(value)) return null;
        String[] parts = value.trim().split("[*xX×]");
        if (parts.length != 2) return null;
        try {
            int width = Integer.parseInt(parts[0].trim());
            int height = Integer.parseInt(parts[1].trim());
            return width > 0 && height > 0 ? width + "x" + height : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private boolean matchesRatio(int width, int height, String value) {
        if (StrUtil.isBlank(value)) return false;
        String[] parts = value.trim().split(":");
        if (parts.length != 2) return false;
        try {
            double requested = Double.parseDouble(parts[0]) / Double.parseDouble(parts[1]);
            return Double.isFinite(requested) && Math.abs((double) width / height - requested) <= 0.01D;
        } catch (NumberFormatException | ArithmeticException ex) {
            return false;
        }
    }

    private void applyLighting(GenerationRequests.Lighting lighting, MediaImageGenerateRequest target) {
        target.setBrightness(lighting.getBrightness());
        target.setColorTemperature(lighting.getColorTemperature());
        target.setKeyLightAzimuth(lighting.getKeyLightAzimuth());
        target.setKeyLightElevation(lighting.getKeyLightElevation());
        target.setRimLightEnabled(lighting.getRimLightEnabled());
        target.setRimLightAzimuth(lighting.getRimLightAzimuth());
        target.setRimLightElevation(lighting.getRimLightElevation());
        StringBuilder instruction = new StringBuilder(StrUtil.blankToDefault(
                target.getPrompt(),
                Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.67")));
        appendLighting(instruction, "亮度", lighting.getBrightness());
        appendLighting(instruction, "色温", lighting.getColorTemperature());
        appendLighting(instruction, "主光方位角", lighting.getKeyLightAzimuth());
        appendLighting(instruction, "主光高度角", lighting.getKeyLightElevation());
        if (lighting.getRimLightEnabled() != null) {
            instruction.append("；轮廓光=").append(Boolean.TRUE.equals(lighting.getRimLightEnabled()) ? "开启" : "关闭");
        }
        appendLighting(instruction, "轮廓光方位角", lighting.getRimLightAzimuth());
        appendLighting(instruction, "轮廓光高度角", lighting.getRimLightElevation());
        target.setPrompt(instruction.toString());
    }

    private void appendLighting(StringBuilder instruction, String label, Integer value) {
        if (value != null) instruction.append('；').append(label).append('=').append(value);
    }

    @Override
    public GenerationResponse generateVideo(GenerationRequests.Video request, GenerationInvocationContext context) {
        return video(request, context, false);
    }

    @Override
    public GenerationResponse submitVideo(GenerationRequests.Video request, GenerationInvocationContext context) {
        return video(request, context, true);
    }

    @Override
    public BillingQuoteVO quoteVideo(GenerationRequests.Video request, GenerationInvocationContext context) {
        requireQuoteRequest(request);
        GenerationInvocationContext trusted = quoteContext(request, requireContext(context), "VIDEO");
        Long projectId = resourceResolver.resolveProjectScope(
                request.getWorkspaceId(), request.getProjectId(), request.getEpisodeId(), trusted.getUserId());
        SessionState session = conversationStore.preview(
                request.getSession(), trusted.getUserId(), request.getWorkspaceId(), projectId, request.getEpisodeId());
        VideoInvocation invocation =
                videoRequest(request, trusted, session.workspaceId(), session.projectId(), session.episodeId());
        validateConversationTurn(session, List.of(storedPrompt(request.getPrompt(), invocation.resources())));
        var quoteImages =
                new LinkedHashMap<String, cn.tolim.righthand.application.core.media.dto.AuthorizedImageAssetSnapshot>();
        for (ResolvedResource resource : invocation.resources()) {
            if ("IMAGE".equals(resource.mediaType())) {
                quoteImages.putIfAbsent(resource.url(), resource.imageSnapshot());
            }
        }
        invocation.request().setQuoteReferenceImages(quoteImages);
        return mediaBillingQuoteService.quoteReadOnlyVideo("MEDIA_VIDEO", invocation.request(), 1);
    }

    private GenerationResponse video(
            GenerationRequests.Video request, GenerationInvocationContext context, boolean deferred) {
        GenerationInvocationContext trusted = canvasContext(request, requireContext(context), "VIDEO");
        return withSessionLock(request, trusted, "VIDEO", () -> generateVideoLocked(request, trusted, deferred));
    }

    private GenerationResponse generateVideoLocked(
            GenerationRequests.Video request, GenerationInvocationContext trusted, boolean deferred) {
        Long projectId = resourceResolver.resolveProjectScope(
                request.getWorkspaceId(), request.getProjectId(), request.getEpisodeId(), trusted.getUserId());
        SessionState session = conversationStore.open(
                request.getSession(),
                trusted.getUserId(),
                request.getWorkspaceId(),
                projectId,
                request.getEpisodeId(),
                createKey("VIDEO", request.getClientRequestId()),
                nodeObjectId(request));
        projectId = session.projectId();
        String requestHash = requestHash("VIDEO", request, trusted, session);
        GenerationResponse existing = existing(session, request, requestHash, trusted.getUserId());
        if (existing != null) return existing;
        requireSessionIdle(session);
        VideoInvocation invocation =
                videoRequest(request, trusted, session.workspaceId(), projectId, session.episodeId());
        List<ResolvedResource> resources = invocation.resources();
        MediaVideoGenerateRequest mediaRequest = invocation.request();
        validateConversationTurn(session, List.of(storedPrompt(request.getPrompt(), resources)));
        MediaTaskResponse task = submitNodeGeneration(
                request,
                trusted,
                "VIDEO",
                requestHash,
                () -> deferred
                        ? mediaGenerationService.submitVideo(mediaRequest)
                        : mediaGenerationService.generateVideo(mediaRequest));
        Turn turn = conversationStore.record(
                session,
                request.getClientRequestId(),
                requestHash,
                List.of(storedPrompt(request.getPrompt(), resources)),
                "VIDEO",
                task);
        refreshConversationTask(session, task);
        return response(task, session.sessionId(), turn.assistantMessageId());
    }

    private String mediaPrompt(
            String prompt,
            List<ResolvedResource> resources,
            Long workspaceId,
            List<GenerationRequests.CanvasTextReference> references,
            Long userId) {
        String resolved = resourceResolver.resolveMentions(prompt, resources);
        String context = resourceResolver.resolveCanvasTextReferences(workspaceId, references, userId);
        return context.isEmpty() ? resolved : StrUtil.blankToDefault(resolved, "") + "\n\n" + context;
    }

    private VideoInvocation videoRequest(
            GenerationRequests.Video request,
            GenerationInvocationContext trusted,
            Long workspaceId,
            Long projectId,
            Long episodeId) {
        List<ResolvedResource> resources =
                resourceResolver.resolve(workspaceId, request.getReferences(), trusted.getUserId());
        MediaVideoGenerateRequest mediaRequest = new MediaVideoGenerateRequest();
        common(request, trusted, mediaRequest, projectId, episodeId);
        mediaRequest.setWorkspaceId(workspaceId);
        mediaRequest.setPrompt(mediaPrompt(
                request.getPrompt(), resources, workspaceId, request.getNodeReferences(), trusted.getUserId()));
        mediaRequest.setDurationSeconds(request.getDurationSeconds());
        mediaRequest.setAspectRatio(request.getAspectRatio());
        mediaRequest.setAudio(request.getAudio());
        mediaRequest.setBgm(request.getBgm());
        mediaRequest.setAudioType(request.getAudioType());
        mediaRequest.setVoiceId(request.getVoiceId());
        Map<String, Object> options = resourceResolver.sanitizeParameters(request.getParameters());
        cn.tolim.righthand.application.core.generation.service.GenerationVideoReferences.apply(
                mediaRequest, resources, options, mediaUrlResolver);
        return new VideoInvocation(mediaRequest, List.copyOf(resources));
    }

    @Override
    public GenerationHistoryResponse history(
            Long sessionId, Long beforeSeq, Integer limit, GenerationInvocationContext context) {
        GenerationInvocationContext trusted = requireContext(context);
        return conversationStore.history(sessionId, beforeSeq, limit, trusted.getUserId());
    }

    @Override
    public GenerationSessionPage sessions(Integer pageNum, Integer pageSize, GenerationInvocationContext context) {
        GenerationInvocationContext trusted = requireContext(context);
        return conversationStore.sessions(pageNum, pageSize, trusted.getUserId());
    }

    @Override
    public GenerationTaskView task(Long taskId, GenerationInvocationContext context) {
        GenerationInvocationContext trusted = requireContext(context);
        MediaTaskResponse task = mediaGenerationService.queryTaskByOwner(taskId, trusted.getUserId());
        conversationStore.complete(task);
        GenerationTaskView view = GenerationTaskView.from(task);
        TaskBinding canvasBinding = canvasMapper.selectTaskBinding(taskId);
        if (view != null
                && canvasBinding != null
                && "TEXT".equals(canvasBinding.getMediaType())
                && view.getTextContent() != null) {
            view.setTextContent(CanvasPlainText.normalize(view.getTextContent(), canvasBinding.getResultFormat()));
        }
        return view;
    }

    private TextInvocation textRequest(
            GenerationRequests.Text request,
            GenerationInvocationContext context,
            boolean streaming,
            List<MediaTextGenerateRequest.TextMessageItem> history,
            Long workspaceId,
            Long projectId,
            Long episodeId,
            boolean quoteOnly) {
        if (CollectionUtil.isNotEmpty(request.getNodeReferences()) && request.getCanvasNode() == null && !quoteOnly) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.38"));
        }
        String nodeContext = resourceResolver.resolveCanvasTextReferences(
                workspaceId, request.getNodeReferences(), context.getUserId());
        if (StrUtil.isBlank(request.getPrompt())
                && CollectionUtil.isEmpty(request.getMessages())
                && nodeContext.isEmpty()) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.39"));
        }
        MediaTextGenerateRequest target = new MediaTextGenerateRequest();
        target.setModelName(request.getModelName());
        target.setCapabilityCode(request.getCapabilityCode());
        target.setProjectId(projectId);
        target.setEpisodeId(episodeId);
        List<ResolvedResource> promptResources =
                resourceResolver.resolve(workspaceId, request.getReferences(), context.getUserId());
        if (IMAGE_DESCRIBE_FUNC.equals(request.getFuncCode())
                && (promptResources.size() != 1
                        || !"IMAGE".equals(promptResources.get(0).mediaType()))) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.40"));
        }
        String resolvedPrompt = resourceResolver.resolveMentions(request.getPrompt(), promptResources);
        if (!nodeContext.isEmpty()) resolvedPrompt = (resolvedPrompt == null ? "" : resolvedPrompt) + nodeContext;
        List<MediaTextGenerateRequest.TextMessageItem> messages = new ArrayList<>();
        if (StrUtil.isNotBlank(context.getSystemPrompt())) {
            MediaTextGenerateRequest.TextMessageItem system = new MediaTextGenerateRequest.TextMessageItem();
            system.setRole("system");
            system.setContent(context.getSystemPrompt());
            messages.add(system);
        }
        if (CollectionUtil.isNotEmpty(history)) messages.addAll(history);
        ResolvedMessages current =
                resourceResolver.resolveMessages(workspaceId, request.getMessages(), context.getUserId());
        messages.addAll(current.providerMessages());
        List<StoredMessage> stored = new ArrayList<>(current.storedMessages());
        if (CollectionUtil.isNotEmpty(promptResources)) {
            MediaTextGenerateRequest.TextMessageItem referencedPrompt = new MediaTextGenerateRequest.TextMessageItem();
            referencedPrompt.setRole("user");
            referencedPrompt.setContent(resolvedPrompt);
            referencedPrompt.setParts(resourceResolver.toTextParts(promptResources));
            messages.add(referencedPrompt);
            stored.add(storedPrompt(resolvedPrompt, promptResources));
            target.setPrompt(null);
        } else {
            target.setPrompt(resolvedPrompt);
            if (StrUtil.isNotBlank(resolvedPrompt)) stored.add(storedPrompt(resolvedPrompt, List.of()));
        }
        target.setMessages(messages);
        target.setOptions(resourceResolver.sanitizeParameters(request.getParameters()));
        if (context.getStructuredOutputEnabled() != null) {
            target.getOptions().remove("response_format");
            target.getOptions().put(StructuredOutputSupport.ENABLED_KEY, context.getStructuredOutputEnabled());
        }
        target.setStream(streaming);
        target.setReasoningEnabled(request.getReasoningEnabled());
        target.setReasoningLevel(request.getReasoningLevel());
        target.setReasoningBudgetTokens(request.getReasoningBudgetTokens());
        target.setIncludeReasoning(request.getIncludeReasoning());
        trusted(target, request.getClientRequestId(), context, "TEXT");
        if (isPromptEnhancement(request.getFuncCode())) target.setBusinessFuncCode(request.getFuncCode());
        return new TextInvocation(target, stored);
    }

    private static boolean isPromptEnhancement(String code) {
        return "canvas.prompt.optimize.image".equals(code) || "canvas.prompt.optimize.video".equals(code);
    }

    private static void validateTextBusiness(GenerationRequests.Text request, boolean quoteOnly) {
        if (StrUtil.isBlank(request.getFuncCode())) return;
        if (isPromptEnhancement(request.getFuncCode())) {
            if (StrUtil.isBlank(request.getModelName())
                    || StrUtil.isBlank(request.getPrompt())
                    || request.getSession() != null
                    || CollectionUtil.isNotEmpty(request.getMessages())
                    || CollectionUtil.isNotEmpty(request.getNodeReferences())
                    || (request.getResultFormat() != null && !"TEXT".equals(request.getResultFormat()))) {
                throw new ServiceException(Messages.get(
                        "error.application_core.generation.service.impl.generic_generation_facade_impl.41"));
            }
            return;
        }
        if (!IMAGE_DESCRIBE_FUNC.equals(request.getFuncCode())) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.42"));
        }
        if ((!quoteOnly && request.getCanvasNode() == null) || request.getWorkspaceId() == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.43"));
        }
        if (StrUtil.isBlank(request.getModelName())) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.44"));
        }
        if (StrUtil.isBlank(request.getPrompt())
                || request.getSession() != null
                || CollectionUtil.isNotEmpty(request.getMessages())
                || CollectionUtil.isNotEmpty(request.getNodeReferences())) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.45"));
        }
        if (request.getReferences() == null
                || request.getReferences().size() != 1
                || request.getReferences().get(0) == null
                || !"REFERENCE".equalsIgnoreCase(request.getReferences().get(0).getRole())) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.46"));
        }
        if (request.getResultFormat() != null && !"TEXT".equals(request.getResultFormat())) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.47"));
        }
    }

    private void common(
            GenerationRequests.Base request,
            GenerationInvocationContext context,
            MediaImageGenerateRequest target,
            Long projectId,
            Long episodeId) {
        target.setModelName(request.getModelName());
        target.setCapabilityCode(request.getCapabilityCode());
        target.setProjectId(projectId);
        target.setEpisodeId(episodeId);
        target.setUserId(context.getUserId());
        target.setBusinessFuncCode(context.getBusinessFuncCode());
        target.setBizTaskId(context.getBizTaskId());
        target.setBizTaskType(StrUtil.blankToDefault(context.getBizTaskType(), BIZ_TYPE));
        target.setCallId(callId(request.getClientRequestId(), context, "IMAGE"));
        target.setCallIdentity(context.getCallIdentity());
    }

    private void common(
            GenerationRequests.Base request,
            GenerationInvocationContext context,
            MediaVideoGenerateRequest target,
            Long projectId,
            Long episodeId) {
        target.setModelName(request.getModelName());
        target.setCapabilityCode(request.getCapabilityCode());
        target.setProjectId(projectId);
        target.setEpisodeId(episodeId);
        target.setUserId(context.getUserId());
        target.setBusinessFuncCode(context.getBusinessFuncCode());
        target.setBizTaskId(context.getBizTaskId());
        target.setBizTaskType(StrUtil.blankToDefault(context.getBizTaskType(), BIZ_TYPE));
        target.setCallId(callId(request.getClientRequestId(), context, "VIDEO"));
        target.setCallIdentity(context.getCallIdentity());
    }

    private void trusted(
            MediaTextGenerateRequest target,
            String clientRequestId,
            GenerationInvocationContext context,
            String mediaType) {
        target.setUserId(context.getUserId());
        target.setBusinessFuncCode(context.getBusinessFuncCode());
        target.setBizTaskId(context.getBizTaskId());
        target.setBizTaskType(StrUtil.blankToDefault(context.getBizTaskType(), BIZ_TYPE));
        target.setCallId(callId(clientRequestId, context, mediaType));
        target.setCallIdentity(context.getCallIdentity());
        target.setBillingExempt(Boolean.TRUE.equals(context.getBillingExempt()));
        target.setAuthorizedPreHoldCap(context.getAuthorizedPreHoldCap());
    }

    private String callId(String clientRequestId, GenerationInvocationContext context, String mediaType) {
        if (StrUtil.isNotBlank(context.getCallId())) return context.getCallId();
        return SecureUtil.sha256("generic|" + mediaType + "|" + context.getUserId() + "|" + clientRequestId);
    }

    private static List<String> urls(List<ResolvedResource> resources, String mediaType, String role) {
        List<String> result = new ArrayList<>();
        for (ResolvedResource resource : resources) {
            if (mediaType.equals(resource.mediaType()) && (role == null || role.equals(resource.role()))) {
                result.add(resource.url());
            }
        }
        return result;
    }

    private static void rejectNonImage(List<ResolvedResource> resources) {
        if (resources.stream()
                .anyMatch(resource -> !"IMAGE".equals(resource.mediaType()) || !"REFERENCE".equals(resource.role()))) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.48"));
        }
    }

    private MediaTaskResponse submitNodeGeneration(
            GenerationRequests.Base request,
            GenerationInvocationContext context,
            String mediaType,
            String requestHash,
            Supplier<MediaTaskResponse> submitter) {
        if (request.getCanvasNode() == null) return submitter.get();
        return targetBindingService.submitNode(
                request, context.getUserId(), mediaType, requestHash, context.getCallId(), submitter);
    }

    private static GenerationInvocationContext canvasContext(
            GenerationRequests.Base request, GenerationInvocationContext context, String mediaType) {
        if (request.getCanvasNode() == null) return context;
        if (request.getWorkspaceId() == null)
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.49"));
        String callId = "canvas:" + request.getWorkspaceId() + ":" + request.getClientRequestId();
        return GenerationInvocationContext.builder()
                .userId(context.getUserId())
                .systemPrompt(context.getSystemPrompt())
                .structuredOutputEnabled(context.getStructuredOutputEnabled())
                .businessFuncCode(
                        "TEXT".equals(mediaType) && IMAGE_DESCRIBE_FUNC.equals(request.getFuncCode())
                                ? IMAGE_DESCRIBE_FUNC
                                : context.getBusinessFuncCode())
                .bizTaskId(context.getBizTaskId())
                .bizTaskType(StrUtil.blankToDefault(context.getBizTaskType(), "canvas_node"))
                .callId(callId)
                .callIdentity(StrUtil.blankToDefault(context.getCallIdentity(), "canvas-" + mediaType.toLowerCase()))
                .billingExempt(context.getBillingExempt())
                .authorizedPreHoldCap(context.getAuthorizedPreHoldCap())
                .build();
    }

    private static GenerationInvocationContext quoteContext(
            GenerationRequests.Base request, GenerationInvocationContext context, String mediaType) {
        if (request.getWorkspaceId() == null) return context;
        String callId = "canvas-quote:" + request.getWorkspaceId() + ":" + request.getClientRequestId();
        return GenerationInvocationContext.builder()
                .userId(context.getUserId())
                .systemPrompt(context.getSystemPrompt())
                .structuredOutputEnabled(context.getStructuredOutputEnabled())
                .businessFuncCode(
                        "TEXT".equals(mediaType) && IMAGE_DESCRIBE_FUNC.equals(request.getFuncCode())
                                ? IMAGE_DESCRIBE_FUNC
                                : context.getBusinessFuncCode())
                .bizTaskId(context.getBizTaskId())
                .bizTaskType(StrUtil.blankToDefault(context.getBizTaskType(), "canvas_quote"))
                .callId(callId)
                .callIdentity(StrUtil.blankToDefault(
                        context.getCallIdentity(), "canvas-" + mediaType.toLowerCase() + "-quote"))
                .billingExempt(context.getBillingExempt())
                .authorizedPreHoldCap(context.getAuthorizedPreHoldCap())
                .build();
    }

    private static void requireQuoteRequest(GenerationRequests.Base request) {
        if (request == null)
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.50"));
        if (request.getCanvasNode() != null) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.51"));
        }
    }

    private static void emitTask(MediaTaskResponse task, GenerationStreamSink sink, GenerationRequests.Text request) {
        if ("SUCCEEDED".equals(task.getStatus())) {
            String full = task.getTextContent() == null ? "" : task.getTextContent();
            sink.onDone(
                    request.getCanvasNode() == null
                            ? full
                            : CanvasPlainText.normalize(full, request.getResultFormat()));
        } else if ("FAILED".equals(task.getStatus()) || "CANCELLED".equals(task.getStatus())) {
            sink.onFailed(
                    StrUtil.blankToDefault(
                            task.getUserMessage(),
                            StrUtil.blankToDefault(
                                    task.getErrorMessage(),
                                    Messages.get(
                                            "error.application_core.rps.service.impl.rps_form_image_business_service_impl.3"))));
        } else {
            sink.onDetached(task.getTaskId());
        }
    }

    private static GenerationInvocationContext requireContext(GenerationInvocationContext context) {
        if (context == null || context.getUserId() == null || context.getUserId() <= 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.52"));
        }
        return context;
    }

    private static GenerationResponse response(MediaTaskResponse task, Long sessionId, Long messageId) {
        return GenerationResponse.builder()
                .sessionId(JsonSafeId.value(sessionId))
                .messageId(JsonSafeId.value(messageId))
                .task(GenerationTaskView.from(task))
                .build();
    }

    private static GenerationResponse normalizeCanvasResponse(
            GenerationResponse response, GenerationRequests.Text request) {
        if (request.getCanvasNode() != null
                && response != null
                && response.getTask() != null
                && response.getTask().getTextContent() != null) {
            response.getTask()
                    .setTextContent(
                            CanvasPlainText.normalize(response.getTask().getTextContent(), request.getResultFormat()));
        }
        return response;
    }

    private GenerationResponse existing(
            SessionState session, GenerationRequests.Base request, String requestHash, Long userId) {
        GenerationConversationStore.ExistingTurn existing =
                conversationStore.findExisting(session, request.getClientRequestId(), requestHash);
        if (existing == null) return null;
        MediaTaskResponse task = mediaGenerationService.queryTaskLocal(existing.mediaTaskId());
        if (task == null)
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.53"));
        if (request.getCanvasNode() != null) {
            task = targetBindingService.visibleNodeTask(request.getWorkspaceId(), existing.mediaTaskId(), userId);
        }
        return response(task, session.sessionId(), existing.assistantMessageId());
    }

    private void emitExisting(
            GenerationConversationStore.ExistingTurn existing,
            SessionState session,
            GenerationStreamSink sink,
            GenerationRequests.Text request) {
        MediaTaskResponse task = mediaGenerationService.queryTaskLocal(existing.mediaTaskId());
        if (task == null)
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.53"));
        sink.onPrepared(task.getTaskId(), session.sessionId(), existing.assistantMessageId());
        if ("SUCCEEDED".equals(task.getStatus())) {
            String full = task.getTextContent() == null ? "" : task.getTextContent();
            sink.onDone(
                    request.getCanvasNode() == null
                            ? full
                            : CanvasPlainText.normalize(full, request.getResultFormat()));
        } else if ("FAILED".equals(task.getStatus()) || "CANCELLED".equals(task.getStatus())) {
            sink.onFailed(StrUtil.blankToDefault(
                    task.getErrorMessage(),
                    Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.3")));
        } else {
            sink.onDetached(task.getTaskId());
        }
    }

    @SuppressWarnings("unchecked")
    private static String requestHash(
            String mediaType,
            GenerationRequests.Base request,
            GenerationInvocationContext context,
            SessionState session) {
        Map<String, Object> canonical = new LinkedHashMap<>();
        canonical.put("mediaType", mediaType);
        Map<String, Object> requestFields = FINGERPRINT_MAPPER.convertValue(request, Map.class);
        requestFields.remove("session");
        requestFields.remove("workspaceId");
        requestFields.remove("projectId");
        requestFields.remove("episodeId");
        requestFields.remove("stream");
        Object canvasNode = requestFields.get("canvasNode");
        if (canvasNode instanceof Map<?, ?> nodeFields) {
            Map<String, Object> stableNode = new LinkedHashMap<>();
            nodeFields.forEach((key, value) -> stableNode.put(String.valueOf(key), value));
            stableNode.remove("editSessionId");
            stableNode.remove("lockToken");
            requestFields.put("canvasNode", stableNode);
        }
        canonical.put("request", requestFields);
        canonical.put("sessionId", session.sessionId());
        canonical.put("workspaceId", session.workspaceId());
        canonical.put("projectId", session.projectId());
        canonical.put("episodeId", session.episodeId());
        canonical.put("userId", context.getUserId());
        canonical.put("systemPrompt", context.getSystemPrompt());
        if (context.getStructuredOutputEnabled() != null) {
            canonical.put("structuredOutputEnabled", context.getStructuredOutputEnabled());
        }
        canonical.put("businessFuncCode", context.getBusinessFuncCode());
        canonical.put("bizTaskId", context.getBizTaskId());
        canonical.put("bizTaskType", context.getBizTaskType());
        canonical.put("callId", context.getCallId());
        canonical.put("callIdentity", context.getCallIdentity());
        canonical.put("billingExempt", context.getBillingExempt());
        try {
            return SecureUtil.sha256(FINGERPRINT_MAPPER.writeValueAsString(canonical));
        } catch (Exception error) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.54"));
        }
    }

    private static StoredMessage storedPrompt(String prompt, List<ResolvedResource> resources) {
        List<StoredPart> parts = new ArrayList<>(resources.size());
        for (ResolvedResource resource : resources) {
            Map<String, Object> metadata = new LinkedHashMap<>();
            if (resource.fileSize() != null) metadata.put("sizeBytes", resource.fileSize());
            if (StrUtil.isNotBlank(resource.metadataJson())) {
                try {
                    metadata.putAll(com.alibaba.fastjson2.JSON.parseObject(resource.metadataJson()));
                } catch (RuntimeException error) {
                    throw new ServiceException(
                            Messages.get("error.application_core.generation.service.generation_resource_resolver.29"));
                }
            }
            parts.add(new StoredPart(
                    resource.mediaType(),
                    null,
                    resource.resourceId(),
                    resource.role(),
                    resource.url(),
                    resource.mimeType(),
                    metadata));
        }
        return new StoredMessage("user", prompt, null, parts);
    }

    private static String nodeObjectId(GenerationRequests.Base request) {
        return request.getCanvasNode() == null ? null : request.getCanvasNode().getObjectId();
    }

    private static String createKey(String mediaType, String clientRequestId) {
        return SecureUtil.sha256("generic-session|" + mediaType + "|" + clientRequestId);
    }

    private <T> T withSessionLock(
            GenerationRequests.Base request,
            GenerationInvocationContext context,
            String mediaType,
            Supplier<T> action) {
        if (request.getSession() == null) return action.get();
        String scope = request.getSession().getSessionId() == null
                ? "new:" + context.getUserId() + ":" + createKey(mediaType, request.getClientRequestId())
                : "id:" + request.getSession().getSessionId();
        RLock lock = redissonClient.getLock("generation:session:" + scope);
        if (!lock.tryLock())
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.55"));
        try {
            return action.get();
        } finally {
            if (lock.isHeldByCurrentThread()) lock.unlock();
        }
    }

    private static void validateConversationTurn(SessionState session, List<StoredMessage> messages) {
        if (!session.enabled()) return;
        int parts = messages.stream()
                .mapToInt(
                        message -> message.parts() == null ? 0 : message.parts().size())
                .sum();
        if (messages.size() > 20 || parts > 256)
            throw new ServiceException(Messages.get(
                    "error.application_core.generation.service.impl.generation_conversation_store_impl.6"));
    }

    private void requireSessionIdle(SessionState session) {
        if (session == null || !session.enabled()) return;
        Long taskId = conversationStore.activeTaskId(session.sessionId());
        if (taskId == null) return;
        MediaTaskResponse task = mediaGenerationService.queryTaskLocal(taskId);
        if (task != null
                && ("SUCCEEDED".equals(task.getStatus())
                        || "FAILED".equals(task.getStatus())
                        || "CANCELLED".equals(task.getStatus()))) {
            conversationStore.complete(task);
            if (conversationStore.activeTaskId(session.sessionId()) == null) return;
        }
        throw new ServiceException(
                Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.55"));
    }

    private void refreshConversationTask(SessionState session, MediaTaskResponse task) {
        if (session == null || !session.enabled() || task == null || task.getTaskId() == null) return;
        try {
            conversationStore.complete(mediaGenerationService.queryTaskLocal(task.getTaskId()));
        } catch (RuntimeException error) {
            log.error(
                    Messages.get(
                            "log.application_core.generation.service.impl.generic_generation_facade_impl.1",
                            task.getTaskId()),
                    error);
        }
    }

    private record TextInvocation(MediaTextGenerateRequest request, List<StoredMessage> currentMessages) {}

    private record VideoInvocation(MediaVideoGenerateRequest request, List<ResolvedResource> resources) {}
}
