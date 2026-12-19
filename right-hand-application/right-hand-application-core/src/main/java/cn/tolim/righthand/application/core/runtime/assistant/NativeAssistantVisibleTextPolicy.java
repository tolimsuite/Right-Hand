package cn.tolim.righthand.application.core.runtime.assistant;

import cn.tolim.righthand.application.core.assistant.service.AssistantControlTextPresentation;

public final class NativeAssistantVisibleTextPolicy {
    private final AssistantControlTextPresentation delegate = new AssistantControlTextPresentation();

    public String accept(String text) {
        return delegate.accept(text);
    }

    public String finish() {
        return delegate.finish();
    }

    public boolean blocked() {
        return delegate.blocked();
    }

    public static Inspection inspect(String text) {
        var result = AssistantControlTextPresentation.inspect(text);
        return new Inspection(result.visible(), result.blocked());
    }

    public record Inspection(String visible, boolean blocked) {}
}
