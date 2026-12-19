package cn.tolim.righthand.application.core.media.provider;

import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.support.exception.ServiceException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record TextProviderFailureEvidence(
        String message, Integer httpStatus, String errorDetailJson, Map<String, Object> usage) {

    public TextProviderFailureEvidence {
        message = message == null || message.isBlank() ? "上游请求失败" : message;
        usage = usage == null || usage.isEmpty() ? null : Collections.unmodifiableMap(new LinkedHashMap<>(usage));
    }

    public ServiceException asException() {
        ServiceException exception =
                httpStatus == null ? new ServiceException(message) : new ServiceException(message, httpStatus);
        String snapshot = TextFailureBillingPolicy.withObservedUsage(errorDetailJson, usage);
        if (TaskErrorSnapshot.read(snapshot) != null) {
            exception.setTaskErrorJson(snapshot);
        }
        return exception;
    }

    public TextProviderFailureEvidence withResponseMetadata(java.net.http.HttpResponse<?> response) {
        if (response == null || TaskErrorSnapshot.read(errorDetailJson) == null) return this;
        try {
            var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            var root = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.readTree(errorDetailJson);
            var metadata = root.putObject("providerHttpResponse");
            metadata.put("protocol", response.version().name());
            metadata.put("status", response.statusCode());
            for (String name : new String[] {"x-request-id", "request-id", "cf-ray"})
                response.headers()
                        .firstValue(name)
                        .filter(value -> value.matches("[a-zA-Z0-9_.:/-]{1,128}"))
                        .ifPresent(value -> metadata.put(name, value));
            return new TextProviderFailureEvidence(message, httpStatus, mapper.writeValueAsString(root), usage);
        } catch (java.io.IOException invalid) {
            return this;
        }
    }

    public ProviderSubmitResult toSubmitResult() {
        String snapshot = TextFailureBillingPolicy.withObservedUsage(errorDetailJson, usage);
        var error = TaskErrorSnapshot.read(snapshot);
        boolean confirmed = error != null && TextFailureBillingPolicy.isConfirmedTerminalFailure(snapshot);
        return ProviderSubmitResult.builder()
                .rawResponse(message)
                .errorDetailJson(snapshot)
                .usage(usage)
                .confirmedFailureCode(confirmed ? error.getErrorCode() : null)
                .submissionHttpStatus(httpStatus)
                .submissionErrorMessage(message)
                .build();
    }
}
