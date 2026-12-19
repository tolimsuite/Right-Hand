package cn.tolim.righthand.communal.image;

public record DetectImageObjectsInput(
        ImageSource source,
        int imageWidth,
        int imageHeight,
        long imageBytes,
        String imageFormat,
        String requestTraceId) {}
