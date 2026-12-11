package cn.tolim.righthand.communal.error;

public interface ErrorCode {

    ErrorCodeDomain domain();

    int number();

    String messageKey();

    HttpStatus httpStatus();

    default boolean deprecated() {
        return false;
    }

    default String code() {
        return domain().prefix() + "_" + number();
    }

    static void validate(ErrorCode errorCode) {
        if (!errorCode.domain().contains(errorCode.number())) {
            throw new IllegalArgumentException("Error code number out of domain range: " + errorCode.number());
        }
        if (errorCode.messageKey().isBlank()) {
            throw new IllegalArgumentException("Error code messageKey is blank: " + errorCode.code());
        }
        if (errorCode.httpStatus() == null) {
            throw new IllegalArgumentException("Error code httpStatus is missing: " + errorCode.code());
        }
    }
}
