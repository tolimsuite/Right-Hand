package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.domain.media.ImageFormat;
import com.fasterxml.jackson.annotation.JsonCreator;

public enum ImageFormatRequest {

    PNG(ImageFormat.PNG),
    JPEG(ImageFormat.JPEG);

    private final ImageFormat format;

    ImageFormatRequest(ImageFormat format) {
        this.format = format;
    }

    public ImageFormat format() {
        return format;
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static ImageFormatRequest fromWire(String wireValue) {
        return switch (ImageFormat.fromWire(wireValue)) {
            case PNG -> PNG;
            case JPEG -> JPEG;
        };
    }
}
