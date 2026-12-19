package cn.tolim.righthand.application.core.model.constants;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class AiModelCapabilityConstants {
    private AiModelCapabilityConstants() {}

    public static final int IMAGE_MODEL_TYPE_TEXT_TO_IMAGE = 1;
    public static final int IMAGE_MODEL_TYPE_IMAGE_TO_IMAGE = 2;
    public static final int IMAGE_MODEL_TYPE_UPSCALE = 3;
    public static final int IMAGE_MODEL_TYPE_EDIT = 4;
    public static final List<String> IMAGE_SIZE_OPTIONS = Collections.unmodifiableList(Arrays.asList("1K", "2K", "4K"));

    public static final List<String> IMAGE_ASPECT_RATIO_OPTIONS = Collections.unmodifiableList(
            Arrays.asList("1:1", "2:3", "3:2", "3:4", "4:3", "7:9", "9:7", "9:16", "9:21", "16:9", "21:9"));

    public static final String IMAGE_DEFAULT_SIZE = "2K";

    public static final String IMAGE_DEFAULT_ASPECT_RATIO = "1:1";
    public static final List<String> VIDEO_SIZE_OPTIONS = Collections.unmodifiableList(Arrays.asList("720P", "1080P"));

    public static final List<String> VIDEO_ASPECT_RATIO_OPTIONS =
            Collections.unmodifiableList(Arrays.asList("16:9", "9:16", "1:1", "4:3", "3:4"));

    public static final List<Integer> VIDEO_DURATION_OPTIONS =
            Collections.unmodifiableList(Arrays.asList(5, 10, 15, 30));

    public static final String VIDEO_DEFAULT_SIZE = "1080P";

    public static final String VIDEO_DEFAULT_ASPECT_RATIO = "16:9";

    public static final Integer VIDEO_DEFAULT_DURATION_SECONDS = 5;
}
