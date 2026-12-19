package cn.tolim.righthand.application.core.model.vo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.io.Serializable;
import java.util.List;
import java.util.Map;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class CapabilityVO implements Serializable {
    private static final long serialVersionUID = 1L;

    private List<String> sizeOptions;

    private List<String> targetResolutionOptions;

    private Map<String, List<String>> upscalePairs;

    private Boolean supportsInterpolation;
    private Boolean supportsSlowMotion;

    private String defaultSize;

    private List<String> aspectRatioOptions;

    private String defaultAspectRatio;

    private List<Integer> durationOptions;

    private Integer defaultDurationSeconds;

    private String klingScenario;

    private String videoScenario;

    private List<String> seedanceTaskTypeOptions;

    private List<String> allowedScenes;

    private List<String> outputFormatOptions;

    private String defaultOutputFormat;

    private List<Integer> outputFpsOptions;

    private Integer defaultOutputFps;

    private Integer maxPromptCharacters;

    private Integer maxPromptCharactersCjk;

    private List<String> audioModeOptions;

    private Boolean supportsAudio;

    private Boolean defaultAudio;

    private Boolean supportsReferenceAudio;

    private Boolean referenceAudioRequiresVisualInput;

    private Integer maxReferenceAudios;

    private java.math.BigDecimal referenceAudioMinDurationSeconds;

    private java.math.BigDecimal referenceAudioMaxDurationSeconds;

    private java.math.BigDecimal referenceAudioMaxTotalDurationSeconds;

    private List<String> referenceAudioFormats;

    private java.math.BigDecimal referenceAudioMaxFileSizeMb;

    private Boolean defaultGenerateAudio;

    private Boolean supportsBgm;

    private Boolean supportsVoiceId;

    private List<String> audioTypes;

    private Boolean supportsElements;

    private Integer maxElements;

    private Boolean elementTypeRequired;

    private Boolean supportsVideoInput;

    private Integer maxReferenceVideos;

    private Integer maxReferenceMaterials;

    private java.math.BigDecimal referenceVideoMinDurationSeconds;
    private java.math.BigDecimal referenceVideoMaxDurationSeconds;
    private java.math.BigDecimal referenceVideoMaxTotalDurationSeconds;
    private java.math.BigDecimal maxInputOutputVideoDurationSeconds;
    private List<String> referenceVideoFormats;
    private java.math.BigDecimal referenceVideoMaxFileSizeMb;
    private Integer referenceVideoMinDimensionPixels;
    private Integer referenceVideoMaxDimensionPixels;
    private Long referenceVideoMinPixels;
    private Long referenceVideoMaxPixels;
    private Double referenceVideoMinAspectRatio;
    private Double referenceVideoMaxAspectRatio;
    private Double referenceVideoMinFps;
    private Double referenceVideoMaxFps;

    private Map<String, Object> referenceVideoRules;

    private Boolean supportsVoiceControl;

    private String audioOperation;

    private Boolean ttsTextRequired;
    private Boolean ttsVoiceRequired;

    private List<String> builtInVoiceOptions;
    private List<String> audioFormatOptions;
    private String defaultAudioFormat;
    private List<Integer> audioSampleRateOptions;
    private Integer defaultAudioSampleRate;

    private Boolean supportsAudioStreaming;
    private Boolean supportsTimestamp;
    private Integer speechRateMin;
    private Integer speechRateMax;
    private Integer loudnessRateMin;
    private Integer loudnessRateMax;
    private Integer pitchMin;
    private Integer pitchMax;
    private List<String> emotionOptions;
    private Boolean supportsEmotionScale;

    private Boolean voiceSampleRequired;
    private List<String> voiceSampleFormats;
    private java.math.BigDecimal voiceSampleMaxFileSizeMb;

    private Boolean allowCustomWH;

    private Map<String, Map<String, Object>> providerParameters;

    private Boolean promptOptional;

    private Map<String, Map<String, Object>> sceneRules;

    private Integer maxReferenceImages;

    private Integer minReferenceImages;

    private List<String> referenceImageFormats;
    private java.math.BigDecimal referenceImageMaxFileSizeMb;
    private Integer referenceImageMinDimensionPixels;
    private Integer referenceImageMaxDimensionPixels;
    private Double referenceImageMinAspectRatio;
    private Double referenceImageMaxAspectRatio;

    private Long referenceImageMinPixels;
    private Long referenceImageMaxPixels;

    private java.math.BigDecimal maxInputMediaTotalFileSizeMb;

    private Integer inputMediaMaxUrlLength;

    private Boolean supportsBase64Image;

    private Boolean base64ImageEnabled;

    private List<String> inputModalities;
    private List<String> outputModalities;

    private Boolean supportsImageInput;
    private Boolean supportsAudioInput;
    private Boolean supportsDocumentInput;
    private Integer maxInputImages;
    private Integer maxInputVideos;
    private Integer maxInputAudios;
    private Integer maxInputDocuments;

    private List<String> inputImageFormats;
    private List<String> inputVideoFormats;
    private List<String> inputAudioFormats;
    private List<String> inputDocumentFormats;
    private java.math.BigDecimal maxInputImageFileSizeMb;
    private java.math.BigDecimal maxInputVideoFileSizeMb;
    private java.math.BigDecimal maxInputAudioFileSizeMb;
    private java.math.BigDecimal maxInputDocumentFileSizeMb;
    private java.math.BigDecimal minInputVideoDurationSeconds;
    private java.math.BigDecimal maxInputVideoDurationSeconds;
    private java.math.BigDecimal minInputAudioDurationSeconds;
    private java.math.BigDecimal maxInputAudioDurationSeconds;
    private java.math.BigDecimal maxInputVideoTotalDurationSeconds;
    private java.math.BigDecimal maxInputAudioTotalDurationSeconds;
    private Integer maxInputDocumentPages;

    private Integer inputImageMinDimensionPixels;
    private Integer inputImageMaxDimensionPixels;
    private Long inputImageMinPixels;
    private Long inputImageMaxPixels;
    private Double inputImageMinAspectRatio;
    private Double inputImageMaxAspectRatio;
    private Integer inputVideoMinDimensionPixels;
    private Integer inputVideoMaxDimensionPixels;
    private Long inputVideoMinPixels;
    private Long inputVideoMaxPixels;
    private Double inputVideoMinAspectRatio;
    private Double inputVideoMaxAspectRatio;
    private Double inputVideoMinFps;
    private Double inputVideoMaxFps;

    private Integer inputImageHighCountThreshold;
    private Integer inputImageHighCountMaxDimensionPixels;

    private List<String> inputMediaAllowedMessageRoles;

    private Integer contextWindowTokens;
    private Integer maxOutputTokens;
    private Long minOutputPixels;
    private Long maxOutputPixels;
    private Double minOutputAspectRatio;
    private Double maxOutputAspectRatio;

    private Boolean supportsReasoning;
    private Boolean supportsReasoningDisable;
    private Boolean supportsReasoningContent;
    private Boolean returnsReasoningContent;
    private Boolean supportsReasoningBudget;
    private Boolean defaultReasoningEnabled;
    private Integer defaultReasoningBudgetTokens;
    private Integer maxReasoningBudgetTokens;
    private String defaultReasoningLevel;
    private List<String> allowedReasoningLevels;
    private String reasoningApiStyle;

    private Boolean supportsStreaming;
    private Boolean supportsToolCalling;
    private Boolean supportsChatPrefix;
    private Boolean supportsStructuredOutput;
    private Boolean supportsContextCaching;
    private Boolean supportsBuiltinTools;
}
