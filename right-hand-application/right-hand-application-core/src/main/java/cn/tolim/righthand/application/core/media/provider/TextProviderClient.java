package cn.tolim.righthand.application.core.media.provider;

import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.support.i18n.Messages;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.commons.lang3.StringUtils;

public interface TextProviderClient {

    int TEXT_SYNC_RAW_SNAPSHOT_CAP = 100_000;

    String protocol();

    default boolean supportsProtocol(String protocol) {
        return protocol != null && protocol().equalsIgnoreCase(protocol);
    }

    default boolean supportsNativeNonStream(MediaTextGenerateRequest request) {
        return false;
    }

    default void validateNativeNonStream(MediaTextGenerateRequest request) {
        if (Boolean.TRUE.equals(request.getRequireNativeNonStream()) && !supportsNativeNonStream(request)) {
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.application_core.media.provider.text_provider_client.1"));
        }
    }

    default boolean supportsNativeJsonSchema() {
        return false;
    }

    default boolean supportsNativeToolCalling() {
        return false;
    }

    default ProviderTaskResult cancel(AiModelConfigVo modelConfig, String providerTaskId) {
        throw new cn.tolim.righthand.support.exception.ServiceException(
                Messages.get("error.application_core.media.provider.text_provider_client.2"));
    }

    default boolean supportsModel(String modelName) {
        if (modelName == null || modelName.isBlank()) {
            return false;
        }
        String marker = protocol().toLowerCase().replace("-text", "").replace("_text", "");
        return modelName.toLowerCase().contains(marker);
    }

    default void validateRequest(AiModelConfigVo modelConfig, MediaTextGenerateRequest request) {}

    default void validateProviderConfiguration(AiModelConfigVo modelConfig, MediaTextGenerateRequest request) {}

    default ProviderSubmitResult submit(AiModelConfigVo modelConfig, MediaTextGenerateRequest request) {
        return submit(modelConfig, request, null, null);
    }

    default ProviderSubmitResult submit(
            AiModelConfigVo modelConfig,
            MediaTextGenerateRequest request,
            java.util.function.Consumer<String> reasoningObserver) {
        return submit(modelConfig, request, null, reasoningObserver);
    }

    default ProviderSubmitResult submit(
            AiModelConfigVo modelConfig,
            MediaTextGenerateRequest request,
            java.util.function.Consumer<String> textObserver,
            java.util.function.Consumer<String> reasoningObserver) {
        return submit(modelConfig, request, textObserver, reasoningObserver, null);
    }

    default ProviderSubmitResult submit(
            AiModelConfigVo modelConfig,
            MediaTextGenerateRequest request,
            java.util.function.Consumer<String> textObserver,
            java.util.function.Consumer<String> reasoningObserver,
            java.util.function.Function<String, String> previewProjector) {
        return submit(modelConfig, request, textObserver, reasoningObserver, null, previewProjector);
    }

    default ProviderSubmitResult submit(
            AiModelConfigVo modelConfig,
            MediaTextGenerateRequest request,
            java.util.function.Consumer<String> textObserver,
            java.util.function.Consumer<String> reasoningObserver,
            java.util.function.Consumer<String> providerReasoningObserver,
            java.util.function.Function<String, String> previewProjector) {
        StringBuilder aggregated = new StringBuilder();
        StringBuilder raw = new StringBuilder();
        AtomicReference<String> errorRef = new AtomicReference<>();
        AtomicReference<String> errorDetail = new AtomicReference<>();
        AtomicReference<Map<String, Object>> usageRef = new AtomicReference<>();
        AtomicReference<MediaTextGenerateRequest.TextMessageItem> toolMessage = new AtomicReference<>();
        AtomicBoolean completed = new AtomicBoolean();
        final int maxRawChars = TEXT_SYNC_RAW_SNAPSHOT_CAP;
        try {
            streamChat(modelConfig, request, new TextStreamCallbacks() {
                @Override
                public void onDelta(String textDelta) {
                    if (textDelta != null) {
                        aggregated.append(textDelta);
                        if (textObserver != null) textObserver.accept(textDelta);
                    }
                }

                @Override
                public String projectPublicTextPreview(String eventJson) {
                    return previewProjector == null ? "" : previewProjector.apply(eventJson);
                }

                @Override
                public void onPublicTextPreviewDelta(String delta) {
                    if (textObserver != null && delta != null) textObserver.accept(delta);
                }

                @Override
                public void onProviderReasoningDelta(String content) {
                    if (providerReasoningObserver != null
                            && Boolean.TRUE.equals(request.getIncludeReasoning())
                            && content != null) providerReasoningObserver.accept(content);
                }

                @Override
                public void onPublicReasoningSummaryDelta(String reasoningDelta) {
                    if (reasoningObserver != null
                            && Boolean.TRUE.equals(request.getIncludeReasoning())
                            && reasoningDelta != null) {
                        reasoningObserver.accept(reasoningDelta);
                    }
                }

                @Override
                public void onToolMessage(MediaTextGenerateRequest.TextMessageItem message) {
                    toolMessage.set(message);
                }

                @Override
                public void onSseDataLine(String dataLine) {
                    if (raw.length() < maxRawChars && dataLine != null) {
                        int room = maxRawChars - raw.length();
                        if (room <= 0) {
                            return;
                        }
                        String chunk = dataLine.length() <= room ? dataLine : dataLine.substring(0, room);
                        raw.append(chunk).append('\n');
                    }
                }

                @Override
                public void onFailure(TextProviderFailureEvidence failure) {
                    if (failure == null) {
                        onError(Messages.get("error.application_core.media.provider.provider_error_sanitizer.1"), null);
                        return;
                    }
                    usageRef.updateAndGet(current -> ProviderUsageSupport.merge(current, failure.usage()));
                    if (TaskErrorSnapshot.read(failure.errorDetailJson()) != null) {
                        errorDetail.set(failure.errorDetailJson());
                    }
                    errorRef.compareAndSet(null, failure.message());
                }

                @Override
                public void onError(String message, Throwable cause) {
                    if (cause instanceof cn.tolim.righthand.support.exception.ServiceException exception)
                        errorDetail.set(exception.getTaskErrorJson());
                    if (errorRef.get() == null) {
                        errorRef.set(StringUtils.defaultIfBlank(
                                message,
                                cause != null
                                        ? cause.getMessage()
                                        : Messages.get(
                                                "error.application_core.media.provider.text_provider_client.4")));
                    }
                }

                @Override
                public void onComplete() {
                    completed.set(true);
                }

                @Override
                public void onUsage(Map<String, Object> usage) {
                    usageRef.updateAndGet(current -> ProviderUsageSupport.merge(current, usage));
                }
            });
        } catch (IOException | RuntimeException e) {
            return new TextProviderFailureEvidence(
                            ProviderErrorSanitizer.safeMessage(
                                    e.getMessage(),
                                    Messages.get("error.application_core.media.provider.provider_error_sanitizer.1")),
                            null,
                            e instanceof cn.tolim.righthand.support.exception.ServiceException exception
                                    ? exception.getTaskErrorJson()
                                    : errorDetail.get(),
                            usageRef.get())
                    .toSubmitResult();
        }
        if (errorRef.get() != null) {
            return new TextProviderFailureEvidence(errorRef.get(), null, errorDetail.get(), usageRef.get())
                    .toSubmitResult();
        }
        if (!completed.get())
            return ProviderSubmitResult.builder()
                    .rawResponse(Messages.get("error.application_core.media.provider.text_provider_client.3"))
                    .usage(usageRef.get())
                    .build();
        boolean hasTools = toolMessage.get() != null
                && toolMessage.get().getToolCalls() != null
                && !toolMessage.get().getToolCalls().isEmpty();
        if (StringUtils.isBlank(aggregated.toString()) && !hasTools)
            return TextFailureBillingPolicy.completedEmptyResponse(usageRef.get())
                    .toSubmitResult();
        String rawStr = raw.length() >= maxRawChars ? raw + "\n...[truncated]" : raw.toString();
        return ProviderSubmitResult.builder()
                .directText(aggregated.toString())
                .toolMessage(toolMessage.get())
                .rawResponse(rawStr)
                .usage(usageRef.get())
                .build();
    }

    void streamChat(AiModelConfigVo modelConfig, MediaTextGenerateRequest request, TextStreamCallbacks callbacks)
            throws IOException;

    default ProviderSubmitResult chatSync(AiModelConfigVo modelConfig, MediaTextGenerateRequest request) {
        return submit(modelConfig, request);
    }

    ProviderTaskResult query(AiModelConfigVo modelConfig, String providerTaskId);
}
