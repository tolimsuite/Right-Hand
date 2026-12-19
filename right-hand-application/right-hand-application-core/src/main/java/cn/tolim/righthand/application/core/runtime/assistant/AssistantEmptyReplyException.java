package cn.tolim.righthand.application.core.runtime.assistant;

final class AssistantEmptyReplyException extends IllegalArgumentException {
    static final String CODE = "MODEL_OUTPUT_EMPTY";

    AssistantEmptyReplyException() {
        super(CODE);
    }
}
