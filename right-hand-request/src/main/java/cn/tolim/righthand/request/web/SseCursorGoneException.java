package cn.tolim.righthand.request.web;

public final class SseCursorGoneException extends RuntimeException {

    public static final String CODE = "SSE_CURSOR_GONE";

    public SseCursorGoneException(long earliestSeq) {
        super("Events before sequence " + earliestSeq + " are no longer retained");
    }
}
