package cn.tolim.righthand.application.core.storyboard.video;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import java.util.Collections;
import java.util.List;

public class VideoReferenceContext {
    private final String videoPrompt;

    private final String userInputText;

    private final List<ResolvedReference> references;

    private final String baseImageUrl;

    private final String lastFrameImageUrl;

    private final AiModelConfigVo modelConfig;

    private final Boolean generateAudio;

    private final int maxReferenceImages;

    public VideoReferenceContext(
            String videoPrompt,
            String userInputText,
            List<ResolvedReference> references,
            String baseImageUrl,
            AiModelConfigVo modelConfig,
            Boolean generateAudio,
            int maxReferenceImages) {
        this(
                videoPrompt,
                userInputText,
                references,
                baseImageUrl,
                null,
                modelConfig,
                generateAudio,
                maxReferenceImages);
    }

    public VideoReferenceContext(
            String videoPrompt,
            String userInputText,
            List<ResolvedReference> references,
            String baseImageUrl,
            String lastFrameImageUrl,
            AiModelConfigVo modelConfig,
            Boolean generateAudio,
            int maxReferenceImages) {
        this.videoPrompt = videoPrompt;
        this.userInputText = userInputText;
        this.references = references == null ? Collections.emptyList() : Collections.unmodifiableList(references);
        this.baseImageUrl = baseImageUrl;
        this.lastFrameImageUrl = lastFrameImageUrl;
        this.modelConfig = modelConfig;
        this.generateAudio = generateAudio;
        this.maxReferenceImages = maxReferenceImages;
    }

    public String getVideoPrompt() {
        return videoPrompt;
    }

    public String getUserInputText() {
        return userInputText;
    }

    public List<ResolvedReference> getReferences() {
        return references;
    }

    public String getBaseImageUrl() {
        return baseImageUrl;
    }

    public String getLastFrameImageUrl() {
        return lastFrameImageUrl;
    }

    public AiModelConfigVo getModelConfig() {
        return modelConfig;
    }

    public Boolean getGenerateAudio() {
        return generateAudio;
    }

    public int getMaxReferenceImages() {
        return maxReferenceImages;
    }
}
