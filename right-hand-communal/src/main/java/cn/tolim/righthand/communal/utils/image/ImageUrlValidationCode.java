package cn.tolim.righthand.communal.utils.image;

public enum ImageUrlValidationCode {
    SUCCESS("success", "校验通过"),

    EMPTY_URL("empty_url", "URL为空"),

    INVALID_URL("invalid_url", "URL非法"),

    UNSUPPORTED_PROTOCOL("unsupported_protocol", "协议不支持"),

    MISSING_HOST("missing_host", "host缺失"),

    PRIVATE_ADDRESS("private_address", "非法地址"),

    CONNECT_FAILED("connect_failed", "连接失败"),

    TIMEOUT("timeout", "请求超时"),

    BAD_STATUS("bad_status", "状态码异常"),

    EMPTY_CONTENT_TYPE("empty_content_type", "类型缺失"),

    NOT_IMAGE("not_image", "非图片资源"),

    HEAD_AND_GET_FAILED("head_and_get_failed", "无法校验"),

    UNKNOWN("unknown", "未知异常");

    private final String code;
    private final String message;

    ImageUrlValidationCode(String code, String message) {
        this.code = code;
        this.message = message;
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}
