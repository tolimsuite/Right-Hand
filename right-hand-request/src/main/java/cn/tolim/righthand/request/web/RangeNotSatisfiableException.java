package cn.tolim.righthand.request.web;

public final class RangeNotSatisfiableException extends RuntimeException {

    public static final String CODE = "RANGE_NOT_SATISFIABLE";

    public RangeNotSatisfiableException() {
        super("Requested byte range is outside the stored content");
    }
}
