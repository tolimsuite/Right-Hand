package cn.tolim.righthand.application.core.media.provider;

import cn.tolim.righthand.application.core.common.error.ErrorNormalizer;
import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorResult;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceResponseMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.Map;

public final class TextFailureBillingPolicy {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String OUTCOME_FIELD = "providerCallOutcome";
    private static final String HTTP_STATUS_FIELD = "providerHttpStatus";
    private static final String OUTCOME_NOT_SENT = "NOT_SENT";
    private static final String OUTCOME_REJECTED_WITHOUT_USAGE = "REJECTED_WITHOUT_USAGE";
    private static final String OUTCOME_USAGE_OBSERVED = "USAGE_OBSERVED";
    private static final String OUTCOME_HTTP_FAILURE_USAGE_UNKNOWN = "HTTP_FAILURE_USAGE_UNKNOWN";
    private static final String OUTCOME_COMPLETED_WITHOUT_USAGE = "COMPLETED_WITHOUT_USAGE";

    private TextFailureBillingPolicy() {}

    public static ServiceException httpFailure(int httpStatus, String safeMessage, Map<String, Object> usage) {
        return httpFailureEvidence(httpStatus, safeMessage, usage).asException();
    }

    public static TextProviderFailureEvidence httpFailureEvidence(
            int httpStatus, String safeMessage, Map<String, Object> usage) {
        return httpFailureEvidence(httpStatus, safeMessage, usage, null, true);
    }

    public static TextProviderFailureEvidence httpFailureEvidence(
            int httpStatus, String safeMessage, Map<String, Object> usage, boolean responseComplete) {
        return httpFailureEvidence(httpStatus, safeMessage, usage, null, responseComplete);
    }

    public static TextProviderFailureEvidence httpFailureEvidence(
            int httpStatus, String safeMessage, Map<String, Object> usage, String preferredSnapshot) {
        return httpFailureEvidence(httpStatus, safeMessage, usage, preferredSnapshot, true);
    }

    public static TextProviderFailureEvidence httpFailureEvidence(
            int httpStatus,
            String safeMessage,
            Map<String, Object> usage,
            String preferredSnapshot,
            boolean responseComplete) {
        return new TextProviderFailureEvidence(
                safeMessage,
                httpStatus,
                httpFailureSnapshot(httpStatus, safeMessage, usage, preferredSnapshot, responseComplete),
                usage);
    }

    public static String httpFailureSnapshot(int httpStatus, String safeMessage, Map<String, Object> usage) {
        return httpFailureSnapshot(httpStatus, safeMessage, usage, null, true);
    }

    public static String httpFailureSnapshot(
            int httpStatus, String safeMessage, Map<String, Object> usage, String preferredSnapshot) {
        return httpFailureSnapshot(httpStatus, safeMessage, usage, preferredSnapshot, true);
    }

    public static String httpFailureSnapshot(
            int httpStatus,
            String safeMessage,
            Map<String, Object> usage,
            String preferredSnapshot,
            boolean responseComplete) {
        TaskErrorResult error = ErrorNormalizer.classify(null, null, httpStatus, safeMessage);
        String snapshot = TaskErrorSnapshot.read(preferredSnapshot) == null
                ? TaskErrorSnapshot.write(error)
                : mergeErrorSnapshot(preferredSnapshot, error);
        snapshot = withCompletionEvidence(snapshot, responseComplete, false);
        if (ProviderUsageSupport.hasAnyProviderUsage(usage)) {
            return withObservedUsage(snapshot, usage, httpStatus);
        }
        if (responseComplete && isFinalHttpRejection(httpStatus)) {
            return withOutcome(snapshot, OUTCOME_REJECTED_WITHOUT_USAGE, httpStatus);
        }
        return withOutcome(snapshot, OUTCOME_HTTP_FAILURE_USAGE_UNKNOWN, httpStatus);
    }

    public static String notSentSnapshot(String message) {
        return withOutcome(TaskErrorSnapshot.write(ErrorNormalizer.classifyByMessage(message)), OUTCOME_NOT_SENT, null);
    }

    public static ServiceException notSent(String message) {
        return notSentEvidence(message).asException();
    }

    public static TextProviderFailureEvidence notSentEvidence(String message) {
        return new TextProviderFailureEvidence(message, null, notSentSnapshot(message), null);
    }

    public static TextProviderFailureEvidence completedEmptyResponse(Map<String, Object> usage) {
        String message = "模型未返回正文";
        TaskErrorResult error = TaskErrorResult.of(TaskErrorCode.RESULT_INVALID);
        error.setUserMessage(message);
        return completedFailure(error, usage, "MODEL_OUTPUT_EMPTY");
    }

    public static TextProviderFailureEvidence completedResponseFailure(String message, Map<String, Object> usage) {
        TaskErrorResult error = ErrorNormalizer.classifyByMessage(message);
        if (TaskErrorCode.UNKNOWN.name().equals(error.getErrorCode()))
            error = TaskErrorResult.of(TaskErrorCode.RESULT_INVALID);
        error.setUserMessage(ProviderErrorSanitizer.safeMessage(
                message, Messages.get("error.application_core.media.provider.text_failure_billing_policy.1")));
        return completedFailure(error, usage, null);
    }

    public static TextProviderFailureEvidence completedInvalidResponse(
            String message, String snapshot, Map<String, Object> usage) {
        TaskErrorResult error = TaskErrorSnapshot.read(snapshot);
        if (error == null) error = TaskErrorResult.of(TaskErrorCode.RESULT_INVALID);
        error.setUserMessage(ProviderErrorSanitizer.safeMessage(
                message, Messages.get("error.application_core.media.provider.text_failure_billing_policy.2")));
        return completedFailure(error, usage, "MODEL_OUTPUT_INVALID");
    }

    private static TextProviderFailureEvidence completedFailure(
            TaskErrorResult error, Map<String, Object> usage, String reason) {
        String snapshot = withCompletionEvidence(TaskErrorSnapshot.write(error), true, true);
        ObjectNode proof = (ObjectNode) readObject(snapshot);
        if (reason != null) proof.put("textModelFailureReason", reason);
        snapshot = proof.toString();
        snapshot = ProviderUsageSupport.hasAnyProviderUsage(usage)
                ? withObservedUsage(snapshot, usage)
                : withOutcome(snapshot, OUTCOME_COMPLETED_WITHOUT_USAGE, null);
        return new TextProviderFailureEvidence(error.getUserMessage(), null, snapshot, usage);
    }

    public static boolean isConfirmedTerminalFailure(String snapshot) {
        JsonNode proof = readObject(snapshot);
        if (proof == null) return false;
        if (OUTCOME_NOT_SENT.equals(proof.path(OUTCOME_FIELD).asText())) return true;
        if (!proof.path("providerResponseComplete").asBoolean(false)) return false;
        return proof.path("providerTextCompletionConfirmed").asBoolean(false)
                || isFinalHttpRejection(proof.path(HTTP_STATUS_FIELD).asInt(-1));
    }

    public static String sanitizedFailureSnapshot(String snapshot) {
        TaskErrorResult error = TaskErrorSnapshot.read(snapshot);
        JsonNode source = readObject(snapshot);
        if (error == null || source == null) return null;
        ObjectNode target = (ObjectNode) readObject(TaskErrorSnapshot.write(error));
        String outcome = source.path(OUTCOME_FIELD).asText();
        if (java.util.Set.of(
                        OUTCOME_NOT_SENT,
                        OUTCOME_REJECTED_WITHOUT_USAGE,
                        OUTCOME_USAGE_OBSERVED,
                        OUTCOME_HTTP_FAILURE_USAGE_UNKNOWN,
                        OUTCOME_COMPLETED_WITHOUT_USAGE)
                .contains(outcome)) target.put(OUTCOME_FIELD, outcome);
        int status = source.path(HTTP_STATUS_FIELD).asInt(-1);
        if (status >= 100 && status <= 599) target.put(HTTP_STATUS_FIELD, status);
        for (String field : new String[] {"providerResponseComplete", "providerTextCompletionConfirmed"})
            if (source.path(field).isBoolean())
                target.put(field, source.path(field).booleanValue());
        String reason = source.path("textModelFailureReason").asText();
        if (java.util.Set.of("MODEL_OUTPUT_EMPTY", "MODEL_OUTPUT_INVALID").contains(reason))
            target.put("textModelFailureReason", reason);
        Map<String, Object> usage = observedUsage(snapshot);
        if (!usage.isEmpty()) target.set("observedProviderUsage", MAPPER.valueToTree(usage));
        JsonNode response = source.path("providerHttpResponse");
        if (response.isObject()) {
            ObjectNode metadata = target.putObject("providerHttpResponse");
            int http = response.path("status").asInt(-1);
            if (http >= 100 && http <= 599) metadata.put("status", http);
            for (String name : new String[] {"protocol", "x-request-id", "request-id", "cf-ray"}) {
                String value = response.path(name).asText("");
                if (value.matches("[a-zA-Z0-9_.:/-]{1,128}")) metadata.put(name, value);
            }
        }
        return target.toString();
    }

    public static String mergeFailureEvidence(String existing, String incoming) {
        String safeIncoming = sanitizedFailureSnapshot(incoming);
        if (safeIncoming == null) return existing;
        String safeExisting = sanitizedFailureSnapshot(existing);
        if (safeExisting == null) return safeIncoming;
        ObjectNode target = (ObjectNode) readObject(safeExisting);
        readObject(safeIncoming).fields().forEachRemaining(entry -> target.set(entry.getKey(), entry.getValue()));
        Map<String, Object> usage =
                ProviderUsageSupport.merge(observedUsage(safeExisting), observedUsage(safeIncoming));
        return usage.isEmpty() ? target.toString() : withObservedUsage(target.toString(), usage);
    }

    private static String withCompletionEvidence(
            String snapshot, boolean responseComplete, boolean textCompletionConfirmed) {
        JsonNode value = readObject(snapshot);
        if (!(value instanceof ObjectNode object)) return snapshot;
        object.put("providerResponseComplete", responseComplete);
        object.put("providerTextCompletionConfirmed", textCompletionConfirmed);
        if (!textCompletionConfirmed) object.remove("textModelFailureReason");
        return object.toString();
    }

    public static String snapshotFrom(Throwable throwable) {
        Throwable current = throwable;
        for (int depth = 0; current != null && depth < 10; depth++) {
            if (current instanceof ServiceException serviceException
                    && TaskErrorSnapshot.read(serviceException.getTaskErrorJson()) != null) {
                return serviceException.getTaskErrorJson();
            }
            current = current.getCause();
        }
        return null;
    }

    public static String withObservedUsage(String snapshot, Map<String, Object> usage) {
        return withObservedUsage(snapshot, usage, null);
    }

    private static String withObservedUsage(String snapshot, Map<String, Object> usage, Integer httpStatus) {
        if (!ProviderUsageSupport.hasAnyProviderUsage(usage)) {
            return snapshot;
        }
        Map<String, Object> actual =
                ProviderUsageSupport.actualUsage(ProviderUsageSupport.merge(observedUsage(snapshot), usage));
        String migrated = TokenDanceResponseMapper.withObservedUsage(snapshot, actual);
        String result = withOutcome(migrated, OUTCOME_USAGE_OBSERVED, httpStatus);
        JsonNode node = readObject(result);
        if (node instanceof ObjectNode object) {
            object.set("observedProviderUsage", MAPPER.valueToTree(actual));
            return object.toString();
        }
        return result;
    }

    public static Map<String, Object> observedUsage(String snapshot) {
        JsonNode node = readObject(snapshot);
        if (node == null || !node.path("observedProviderUsage").isObject()) return Map.of();
        Map<String, Object> values = MAPPER.convertValue(
                node.get("observedProviderUsage"),
                new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {});
        return ProviderUsageSupport.actualUsage(values);
    }

    public static boolean shouldSettle(
            boolean businessSucceeded,
            boolean providerCallStarted,
            String protocol,
            String snapshot,
            Map<String, Object> usage) {
        return businessSucceeded;
    }

    public static boolean isBillableProviderCall(boolean providerCallStarted, String protocol, String snapshot) {
        return shouldSettle(false, providerCallStarted, protocol, snapshot, null);
    }

    public static String mergeErrorSnapshot(String existingSnapshot, TaskErrorResult error) {
        JsonNode existing = readObject(existingSnapshot);
        JsonNode normalized = readObject(TaskErrorSnapshot.write(error));
        if (!(existing instanceof ObjectNode target) || !(normalized instanceof ObjectNode source)) {
            return TaskErrorSnapshot.write(error);
        }
        source.fields().forEachRemaining(entry -> target.set(entry.getKey(), entry.getValue()));
        return target.toString();
    }

    public static boolean isRejectedWithoutUsage(String protocol, String snapshot, Map<String, Object> usage) {
        if (ProviderUsageSupport.hasAnyProviderUsage(usage) || hasOutcome(snapshot, OUTCOME_USAGE_OBSERVED)) {
            return false;
        }
        return hasOutcome(snapshot, OUTCOME_NOT_SENT)
                || hasOutcome(snapshot, OUTCOME_REJECTED_WITHOUT_USAGE)
                || hasOutcome(snapshot, OUTCOME_COMPLETED_WITHOUT_USAGE) && isConfirmedTerminalFailure(snapshot)
                || TokenDanceResponseMapper.isConfirmedRejection(protocol, snapshot);
    }

    private static boolean isFinalHttpRejection(int httpStatus) {
        return switch (httpStatus) {
            case 400,
                    401,
                    402,
                    403,
                    404,
                    405,
                    406,
                    407,
                    409,
                    410,
                    411,
                    412,
                    413,
                    414,
                    415,
                    416,
                    417,
                    421,
                    422,
                    423,
                    424,
                    425,
                    426,
                    428,
                    429,
                    431,
                    451,
                    503 -> true;
            default -> false;
        };
    }

    private static boolean hasOutcome(String snapshot, String expected) {
        JsonNode node = readObject(snapshot);
        return node != null && expected.equals(node.path(OUTCOME_FIELD).asText());
    }

    private static String withOutcome(String snapshot, String outcome, Integer httpStatus) {
        JsonNode node = readObject(snapshot);
        if (!(node instanceof ObjectNode object)) {
            return snapshot;
        }
        object.put(OUTCOME_FIELD, outcome);
        if (httpStatus != null) {
            object.put(HTTP_STATUS_FIELD, httpStatus);
        }
        return object.toString();
    }

    private static JsonNode readObject(String snapshot) {
        if (snapshot == null || TaskErrorSnapshot.read(snapshot) == null) {
            return null;
        }
        try {
            JsonNode node = MAPPER.readTree(snapshot);
            return node != null && node.isObject() ? node : null;
        } catch (Exception ignored) {
            return null;
        }
    }
}
