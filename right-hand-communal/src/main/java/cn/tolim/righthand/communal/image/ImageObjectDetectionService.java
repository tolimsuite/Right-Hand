package cn.tolim.righthand.communal.image;

public interface ImageObjectDetectionService {
    DetectImageObjectsResult detect(DetectImageObjectsInput input, String callerKey);
}
