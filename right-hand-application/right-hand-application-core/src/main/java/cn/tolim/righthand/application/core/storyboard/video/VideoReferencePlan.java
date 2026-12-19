package cn.tolim.righthand.application.core.storyboard.video;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class VideoReferencePlan {
    private final String finalPrompt;

    private final List<String> referenceImageUrls;

    private final String firstFrameImageUrl;

    private final Map<String, Object> extraOptions;

    private VideoReferencePlan(
            String finalPrompt,
            List<String> referenceImageUrls,
            String firstFrameImageUrl,
            Map<String, Object> extraOptions) {
        this.finalPrompt = finalPrompt;
        this.referenceImageUrls = referenceImageUrls == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(referenceImageUrls));
        this.firstFrameImageUrl = firstFrameImageUrl;
        this.extraOptions = extraOptions == null
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(extraOptions));
    }

    public static VideoReferencePlan of(
            String finalPrompt, List<String> referenceImageUrls, String firstFrameImageUrl) {
        return new VideoReferencePlan(finalPrompt, referenceImageUrls, firstFrameImageUrl, null);
    }

    public static VideoReferencePlan of(
            String finalPrompt,
            List<String> referenceImageUrls,
            String firstFrameImageUrl,
            Map<String, Object> extraOptions) {
        return new VideoReferencePlan(finalPrompt, referenceImageUrls, firstFrameImageUrl, extraOptions);
    }

    public String getFinalPrompt() {
        return finalPrompt;
    }

    public List<String> getReferenceImageUrls() {
        return referenceImageUrls;
    }

    public String getFirstFrameImageUrl() {
        return firstFrameImageUrl;
    }

    public Map<String, Object> getExtraOptions() {
        return extraOptions;
    }
}
