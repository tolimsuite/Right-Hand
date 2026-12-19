package cn.tolim.righthand.communal.image;

public interface ImageObjectDetector {
    String provider();

    DetectImageObjectsResult detect(DetectImageObjectsInput input, ImageDetectionConfig config);
}
