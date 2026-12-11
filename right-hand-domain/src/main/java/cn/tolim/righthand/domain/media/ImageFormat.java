package cn.tolim.righthand.domain.media;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;

public enum ImageFormat {

    PNG("png", "image/png"),
    JPEG("jpeg", "image/jpeg");

    private final String wireValue;
    private final String mediaType;

    ImageFormat(String wireValue, String mediaType) {
        this.wireValue = wireValue;
        this.mediaType = mediaType;
    }

    public String wireValue() {
        return wireValue;
    }

    public String mediaType() {
        return mediaType;
    }

    public static ImageFormat fromWire(String wireValue) {
        for (ImageFormat format : values()) {
            if (format.wireValue.equals(wireValue)) {
                return format;
            }
        }
        throw new BizException(CommunalErrorCode.INVALID_ENUM_CODE, wireValue);
    }
}
