package cn.tolim.righthand.application.core.media.reference;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ImageReferenceRenderPlan {
    private final String finalPrompt;

    private final List<String> referenceImageUrls;

    private ImageReferenceRenderPlan(String finalPrompt, List<String> referenceImageUrls) {
        this.finalPrompt = finalPrompt;
        this.referenceImageUrls = referenceImageUrls == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(referenceImageUrls));
    }

    public static ImageReferenceRenderPlan of(String finalPrompt, List<String> referenceImageUrls) {
        return new ImageReferenceRenderPlan(finalPrompt, referenceImageUrls);
    }

    public String getFinalPrompt() {
        return finalPrompt;
    }

    public List<String> getReferenceImageUrls() {
        return referenceImageUrls;
    }
}
