package cn.tolim.righthand.communal.utils.image;

public final class ImageUrlValidationResult {
    private final boolean valid;
    private final ImageUrlValidationCode code;
    private final Integer httpStatus;
    private final String contentType;
    private final boolean fallbackGet;

    private ImageUrlValidationResult(
            boolean valid, ImageUrlValidationCode code, Integer httpStatus, String contentType, boolean fallbackGet) {
        this.valid = valid;
        this.code = code;
        this.httpStatus = httpStatus;
        this.contentType = contentType;
        this.fallbackGet = fallbackGet;
    }

    public static ImageUrlValidationResult ok(Integer httpStatus, String contentType, boolean fallbackGet) {
        return new ImageUrlValidationResult(true, ImageUrlValidationCode.SUCCESS, httpStatus, contentType, fallbackGet);
    }

    public static ImageUrlValidationResult fail(ImageUrlValidationCode code) {
        return new ImageUrlValidationResult(false, code, null, null, false);
    }

    public static ImageUrlValidationResult fail(
            ImageUrlValidationCode code, Integer httpStatus, String contentType, boolean fallbackGet) {
        return new ImageUrlValidationResult(false, code, httpStatus, contentType, fallbackGet);
    }

    public boolean isValid() {
        return valid;
    }

    public ImageUrlValidationCode getCode() {
        return code;
    }

    public Integer getHttpStatus() {
        return httpStatus;
    }

    public String getContentType() {
        return contentType;
    }

    public boolean isFallbackGet() {
        return fallbackGet;
    }

    @Override
    public String toString() {
        return "ImageUrlValidationResult{"
                + "valid=" + valid
                + ", code=" + (code != null ? code.getCode() : null)
                + ", httpStatus=" + httpStatus
                + ", contentType='" + contentType + '\''
                + ", fallbackGet=" + fallbackGet
                + '}';
    }
}
