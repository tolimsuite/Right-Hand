package cn.tolim.righthand.application.core.runtime.assistant.correction;

import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.assistant.error.AssistantServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.Locale;

public final class AssistantDecisionCorrectionCommandNamespace {
    public static final String PREFIX = "right-hand.ndc.internal.";
    public static final String SLOT_TYPE = "NATIVE_DECISION_CORRECTION_SLOT";
    public static final String BOUND_TYPE = "NATIVE_DECISION_CORRECTION_BOUND";

    private AssistantDecisionCorrectionCommandNamespace() {}

    public static String slotKey(Long runId) {
        return key("slot", runId);
    }

    public static String boundKey(Long runId) {
        return key("bound", runId);
    }

    public static boolean isReservedClientRequestId(String value) {
        return value != null && value.toLowerCase(Locale.ROOT).startsWith(PREFIX);
    }

    public static boolean isInternalCommandType(String value) {
        return SLOT_TYPE.equals(value) || BOUND_TYPE.equals(value);
    }

    public static void requireExternalClientRequestId(String value) {
        if (value == null || !value.matches("[A-Za-z0-9._:-]{1,64}"))
            throw new AssistantServiceException(
                    422,
                    "ASSISTANT_COMMAND_KEY_INVALID",
                    Messages.get(
                            "error.application_core.runtime.assistant.correction.assistant_decision_correction_command_namespace.1"),
                    null);
        if (isReservedClientRequestId(value))
            throw new AssistantServiceException(
                    422,
                    "ASSISTANT_INTERNAL_COMMAND_KEY_RESERVED",
                    Messages.get(
                            "error.application_core.runtime.assistant.correction.assistant_decision_correction_command_namespace.2"),
                    null);
    }

    private static String key(String kind, Long runId) {
        if (runId == null || runId < 1) throw new IllegalArgumentException("runId");
        String key =
                PREFIX + kind + "." + SecureUtil.sha256(String.valueOf(runId)).substring(0, 40);
        if (key.length() > 64) throw new IllegalStateException("Internal command key is too long");
        return key;
    }
}
