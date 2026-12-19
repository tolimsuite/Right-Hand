package cn.tolim.righthand.application.core.runtime.tool;

import cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext;
import cn.tolim.righthand.application.core.runtime.service.RuntimeToolRegistry;
import java.util.List;

public interface RuntimeToolProvider {
    List<RuntimeToolRegistry.Descriptor> descriptors();

    default java.util.Map<String, Object> hostOwnedInputDefaults(RuntimeToolRegistry.Descriptor descriptor) {
        return java.util.Map.of();
    }

    default java.util.Set<String> capabilityIndependentInputFields(RuntimeToolRegistry.Descriptor descriptor) {
        return java.util.Set.of();
    }

    enum OutputReferenceKind {
        UNKNOWN,
        RUNTIME_ARTIFACT,
        TARGET_REFERENCE,
        OBSERVATION,
        DURABLE_RECEIPT
    }

    default String planningArtifactType(RuntimeToolRegistry.Descriptor descriptor) {
        return null;
    }

    default boolean requiresExecutionCheckpoint(RuntimeToolRegistry.Descriptor descriptor) {
        return false;
    }

    default String activitySubject(RuntimeToolRegistry.Descriptor descriptor) {
        return null;
    }

    enum BillingMediaType {
        TEXT,
        IMAGE,
        VIDEO,
        AUDIO,
        MUSIC
    }

    default BillingMediaType billingMediaType(RuntimeToolRegistry.Descriptor descriptor) {
        return null;
    }

    default BillingMediaType modelCatalogMediaType(RuntimeToolRegistry.Descriptor descriptor) {
        return null;
    }

    default cn.tolim.righthand.application.core.model.vo.AiModelVO projectModelCatalog(
            RuntimeToolRegistry.Descriptor descriptor, cn.tolim.righthand.application.core.model.vo.AiModelVO model) {
        return model;
    }

    default java.util.Map<String, Object> modelCatalogInputSupport(
            RuntimeToolRegistry.Descriptor descriptor, cn.tolim.righthand.application.core.model.vo.AiModelVO model) {
        return java.util.Map.of();
    }

    default String persistedMediaType(RuntimeToolRegistry.Descriptor descriptor) {
        BillingMediaType media = billingMediaType(descriptor);
        return media == null ? null : media == BillingMediaType.MUSIC ? "AUDIO" : media.name();
    }

    default String completedOperationIdentity(
            RuntimeToolRegistry.Descriptor descriptor, String argumentsJson, String preparedPayloadJson) {
        return cn.hutool.crypto.SecureUtil.sha256(argumentsJson);
    }

    default OutputReferenceKind planningOutputReferenceKind(RuntimeToolRegistry.Descriptor descriptor) {
        return OutputReferenceKind.UNKNOWN;
    }

    default RuntimeToolAvailability availability(
            RuntimeToolAvailabilityContext context, RuntimeToolRegistry.Descriptor descriptor) {
        return RuntimeToolAvailability.enabled();
    }

    default RuntimeToolBudgetOffer budgetOffer(
            RuntimeToolAvailabilityContext context, RuntimeToolRegistry.Descriptor descriptor) {
        List<String> media = descriptor.requiredCapabilities().stream()
                .filter(List.of("TEXT", "IMAGE", "VIDEO", "AUDIO", "MUSIC")::contains)
                .toList();
        List<String> capabilities = descriptor.requiredCapabilities().stream()
                .filter(value -> !media.contains(value))
                .toList();
        return new RuntimeToolBudgetOffer(List.of(), capabilities, media);
    }

    default RuntimeToolPreparation prepare(RuntimeToolInvocation invocation) {
        return new RuntimeToolPreparation(invocation.getArgumentsJson(), null, invocation.getOperationScope());
    }

    RuntimeToolResult execute(RuntimeToolInvocation invocation);

    default void releaseUnsubmitted(RuntimeToolPreparedInvocation prepared) {}

    default RuntimeToolResult reconcilePrepared(RuntimeToolPreparedInvocation prepared) {
        return RuntimeToolResult.unknown("TOOL_RECEIPT_NOT_FOUND", "\u64cd\u4f5c\u56de\u6267\u5f85\u5bf9\u8d26");
    }

    enum SubmissionEntryEvidence {
        UNKNOWN,
        NO_ENTRY_PROVEN
    }

    default SubmissionEntryEvidence inspectSubmissionEntry(
            RuntimeToolPreparedInvocation prepared, BillingBudgetContext budget) {
        return SubmissionEntryEvidence.UNKNOWN;
    }

    default RuntimeToolResult executePrepared(
            RuntimeToolPreparedInvocation prepared, BillingBudgetContext billingBudgetContext) {
        RuntimeToolInvocation invocation = new RuntimeToolInvocation();
        invocation.setRunId(prepared.getRunId());
        invocation.setUserId(prepared.getUserId());
        invocation.setRuntimeStepId(prepared.getRuntimeStepId());
        invocation.setPlanRevision(prepared.getPlanRevision());
        invocation.setStableStepId(prepared.getStableStepId());
        invocation.setAttemptNo(prepared.getAttemptNo());
        invocation.setOperationKind(prepared.getOperationKind());
        invocation.setToolCode(prepared.getToolCode());
        invocation.setContractVersion(prepared.getContractVersion());
        invocation.setSchemaDigest(prepared.getSchemaDigest());
        invocation.setArgumentsJson(prepared.getPreparedPayloadJson());
        invocation.setArgumentsDigest(prepared.getPreparedPayloadDigest());
        invocation.setContextManifestJson(prepared.getContextManifestJson());
        invocation.setApprovalId(prepared.getApprovalId());
        invocation.setApprovedScopeDigest(prepared.getApprovedScopeDigest());
        invocation.setIdempotencyKey(prepared.getIdempotencyKey());
        invocation.setLease(prepared.getStepLease());
        invocation.setOperationScope(prepared.getOperationScope());
        invocation.setBillingBudgetContext(billingBudgetContext);
        return execute(invocation);
    }

    default void validateQuoteReadOnly(RuntimeToolQuoteRequest request) {
        throw new cn.tolim.righthand.support.exception.ServiceException("OPERATION_QUOTE_NOT_SUPPORTED");
    }

    default RuntimeToolPreparation repricePreparedQuote(RuntimeToolQuoteRequest request) {
        throw new cn.tolim.righthand.support.exception.ServiceException("OPERATION_QUOTE_NOT_SUPPORTED");
    }

    default void validatePreparedReferencesReadOnly(
            cn.tolim.righthand.application.core.runtime.tool.RuntimeToolQuoteRequest source) {
        var payload = com.alibaba.fastjson2.JSON.parseObject(source.preparedPayloadJson());
        if (payload != null && payload.containsKey("serverResourceEvidence"))
            throw new cn.tolim.righthand.support.exception.ServiceException("OPERATION_QUOTE_REFERENCE_UNAVAILABLE");
    }
}
