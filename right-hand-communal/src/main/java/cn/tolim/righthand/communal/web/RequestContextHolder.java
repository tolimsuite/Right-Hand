package cn.tolim.righthand.communal.web;

import java.util.Objects;
import java.util.Optional;

public final class RequestContextHolder {

    private static final ThreadLocal<RequestContext> CONTEXT = new ThreadLocal<>();

    private RequestContextHolder() {
    }

    public static void open(RequestContext context) {
        Objects.requireNonNull(context, "context");
        if (CONTEXT.get() != null) {
            throw new IllegalStateException("Request context is already open on this thread");
        }
        CONTEXT.set(context);
    }

    public static RequestContext current() {
        RequestContext context = CONTEXT.get();
        if (context == null) {
            throw new IllegalStateException("No request context is open on this thread");
        }
        return context;
    }

    public static Optional<RequestContext> currentOrEmpty() {
        return Optional.ofNullable(CONTEXT.get());
    }

    public static void clear() {
        CONTEXT.remove();
    }
}
