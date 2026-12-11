package cn.tolim.righthand.communal.web;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

public record RequestContext(String traceId, String userId, String tenantId, String projectId) {

    public RequestContext {
        Validate.notBlank(traceId, "traceId");
        requireOptionalNonBlank(userId, "userId");
        requireOptionalNonBlank(tenantId, "tenantId");
        requireOptionalNonBlank(projectId, "projectId");
    }

    public static RequestContext of(String traceId) {
        return new RequestContext(traceId, null, null, null);
    }

    private static void requireOptionalNonBlank(String value, String name) {
        Validate.isTrue(value == null || !value.isBlank(), CommunalErrorCode.INVALID_ARGUMENT, name);
    }
}
