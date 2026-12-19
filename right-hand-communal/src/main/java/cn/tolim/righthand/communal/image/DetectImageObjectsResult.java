package cn.tolim.righthand.communal.image;

import java.util.List;

public record DetectImageObjectsResult(
        String provider, boolean detected, List<DetectedObject> objects, String providerRequestId) {}
