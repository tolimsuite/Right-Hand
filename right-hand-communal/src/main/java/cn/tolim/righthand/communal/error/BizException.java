package cn.tolim.righthand.communal.error;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public class BizException extends RuntimeException {

    private final ErrorCode errorCode;
    private final List<Object> arguments;

    public BizException(ErrorCode errorCode) {
        this(errorCode, List.of(), null);
    }

    public BizException(ErrorCode errorCode, Object... arguments) {
        this(errorCode, copyOf(arguments), null);
    }

    public BizException(ErrorCode errorCode, Throwable cause, Object... arguments) {
        this(errorCode, copyOf(arguments), cause);
    }

    private BizException(ErrorCode errorCode, List<Object> arguments, Throwable cause) {
        super(ErrorMessageResolver.formatDefault(Objects.requireNonNull(errorCode, "errorCode"),
                arguments.toArray()), cause);
        this.errorCode = errorCode;
        this.arguments = arguments;
    }

    public ErrorCode errorCode() {
        return errorCode;
    }

    public List<Object> arguments() {
        return arguments;
    }

    public String code() {
        return errorCode.code();
    }

    public HttpStatus httpStatus() {
        return errorCode.httpStatus();
    }

    private static List<Object> copyOf(Object[] arguments) {
        List<Object> copy = new ArrayList<>(arguments.length);
        Collections.addAll(copy, arguments);
        return Collections.unmodifiableList(copy);
    }
}
