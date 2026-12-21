package cn.tolim.righthand.application.core.assistant.service;

import cn.tolim.righthand.application.core.assistant.domain.RightHandAssistantSession;
import cn.tolim.righthand.application.core.assistant.error.AssistantServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.Map;

public final class AssistantEntryTransport {
    private AssistantEntryTransport() {}

    public static boolean supported(String value) {
        return "MAIN".equals(value) || "CANVAS".equals(value);
    }

    public static String require(String value) {
        if (!supported(value)) {
            throw new AssistantServiceException(
                    422,
                    "ASSISTANT_SCOPE_UNAVAILABLE",
                    Messages.get("error.application_core.assistant.service.assistant_entry_transport.1"),
                    Map.of("field", "transport"));
        }
        return value;
    }

    public static String resolve(String supplied, Long workspaceId, String moduleCode) {
        return supplied == null ? legacy(workspaceId, moduleCode) : require(supplied);
    }

    public static String of(RightHandAssistantSession session) {
        if (session == null) throw new IllegalArgumentException("Assistant session is required");
        return resolve(session.getEntryTransport(), session.getWorkspaceId(), session.getModuleCode());
    }

    private static String legacy(Long workspaceId, String moduleCode) {
        return workspaceId != null && workspaceId > 0 || "SPATIAL_PREVIS".equals(moduleCode) ? "CANVAS" : "MAIN";
    }
}
