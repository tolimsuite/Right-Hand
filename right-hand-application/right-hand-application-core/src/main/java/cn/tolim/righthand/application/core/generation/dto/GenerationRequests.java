package cn.tolim.righthand.application.core.generation.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.Data;
import lombok.EqualsAndHashCode;

public final class GenerationRequests {
    private GenerationRequests() {}

    @Data
    public abstract static class Base {
        @Size(max = 100, message = "{validation.application_core.generation.dto.generation_requests.1}")
        @Pattern(
                regexp = ".*\\S.*",
                flags = Pattern.Flag.DOTALL,
                message = "{validation.application_core.generation.dto.generation_requests.2}")
        private String modelName;

        @Size(max = 96, message = "{validation.application_core.generation.dto.generation_requests.3}")
        @Pattern(
                regexp = "[a-z][a-z0-9_-]{0,95}",
                message = "{validation.application_core.generation.dto.generation_requests.4}")
        private String capabilityCode;

        @Size(max = 96, message = "{validation.application_core.generation.dto.generation_requests.5}")
        @Pattern(
                regexp = "[a-z][a-z0-9._-]{0,95}",
                message = "{validation.application_core.generation.dto.generation_requests.6}")
        private String funcCode;

        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.7}")
        private Long projectId;

        @Min(value = 0, message = "{validation.application_core.generation.dto.generation_requests.8}")
        private Long episodeId;

        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.9}")
        private Long workspaceId;

        @NotBlank(message = "{validation.application_core.generation.dto.generation_requests.10}")
        @Size(max = 64, message = "{validation.application_core.generation.dto.generation_requests.11}")
        @Pattern(
                regexp = "[A-Za-z0-9._:-]+",
                message = "{validation.application_core.generation.dto.generation_requests.12}")
        private String clientRequestId;

        @Valid
        private Session session;

        @Valid
        private CanvasNode canvasNode;

        @Size(max = 64, message = "{validation.application_core.generation.dto.generation_requests.13}")
        private Map<String, Object> parameters = new LinkedHashMap<>();
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    public static class Text extends Base {
        @Size(max = 100000, message = "{validation.application_core.generation.dto.generation_requests.14}")
        private String prompt;

        @Size(max = 100, message = "{validation.application_core.generation.dto.generation_requests.15}")
        private List<@Valid Message> messages = new ArrayList<>();

        @Size(max = 32, message = "{validation.application_core.generation.dto.generation_requests.16}")
        private List<@Valid ResourceReference> references = new ArrayList<>();

        @Size(max = 20, message = "{validation.application_core.generation.dto.generation_requests.17}")
        private List<@Valid CanvasTextReference> nodeReferences = new ArrayList<>();

        private Boolean stream = Boolean.FALSE;

        @Pattern(
                regexp = "TEXT|MARKDOWN|HTML",
                message = "{validation.application_core.generation.dto.generation_requests.18}")
        private String resultFormat = "TEXT";

        private Boolean reasoningEnabled;

        @Size(max = 20, message = "{validation.application_core.generation.dto.generation_requests.19}")
        private String reasoningLevel;

        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.20}")
        @Max(value = 2000000, message = "{validation.application_core.generation.dto.generation_requests.21}")
        private Integer reasoningBudgetTokens;

        private Boolean includeReasoning;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    public static class Image extends Base {
        @Size(max = 100000, message = "{validation.application_core.generation.dto.generation_requests.14}")
        private String prompt;

        @Size(max = 100000, message = "{validation.application_core.generation.dto.generation_requests.22}")
        private String negativePrompt;

        @Size(max = 30, message = "{validation.application_core.generation.dto.generation_requests.23}")
        private String size;

        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.24}")
        @Max(value = 100, message = "{validation.application_core.generation.dto.generation_requests.25}")
        private Integer expectedImageCount;

        @Size(max = 32, message = "{validation.application_core.generation.dto.generation_requests.16}")
        private List<@Valid ResourceReference> references = new ArrayList<>();

        @Size(max = 20, message = "{validation.application_core.generation.dto.generation_requests.17}")
        private List<@Valid CanvasTextReference> nodeReferences = new ArrayList<>();

        @Valid
        private ImageEdit imageEdit;
    }

    @Data
    public static class ImageEdit {
        @NotBlank(message = "{validation.application_core.generation.dto.generation_requests.26}")
        @Pattern(
                regexp =
                        "REDRAW|ERASE|EXPAND|RELIGHT|LAYER_SPLIT|TOUCH_EDIT|EMOTION|PORTRAIT_TEXTURE|MULTI_VIEW|STYLE_APPLY",
                flags = Pattern.Flag.CASE_INSENSITIVE,
                message = "{validation.application_core.generation.dto.generation_requests.27}")
        private String operation;

        @NotNull(message = "{validation.application_core.generation.dto.generation_requests.28}")
        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.29}")
        private Long sourceResourceId;

        @Size(max = 64, message = "{validation.application_core.generation.dto.generation_requests.30}")
        private String sourceObjectId;

        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.31}")
        private Long sourceExpectedVersion;

        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.32}")
        private Long maskResourceId;

        @Pattern(
                regexp = "BLACK_WHITE|ALPHA",
                flags = Pattern.Flag.CASE_INSENSITIVE,
                message = "{validation.application_core.generation.dto.generation_requests.33}")
        private String maskEncoding;

        @Valid
        private Expand expand;

        @Valid
        private Lighting lighting;

        @Size(max = 8, message = "{validation.application_core.generation.dto.generation_requests.34}")
        private List<@Valid ImageRegion> selections;

        @Size(max = 8, message = "{validation.application_core.generation.dto.generation_requests.35}")
        private List<@Valid FaceExpression> faces;

        @Valid
        private PortraitTexture portrait;

        @Valid
        private Camera camera;

        @Valid
        private Style style;
    }

    @Data
    public static class ImageRegion {
        @NotNull
        private Double x;

        @NotNull
        private Double y;

        @NotNull
        private Double width;

        @NotNull
        private Double height;

        @Size(max = 2000, message = "{validation.application_core.generation.dto.generation_requests.36}")
        private String instruction;
    }

    @Data
    public static class FaceExpression {
        @Valid
        @NotNull
        private ImageRegion region;

        @NotBlank
        @Size(max = 80, message = "{validation.application_core.generation.dto.generation_requests.37}")
        private String expression;
    }

    @Data
    public static class PortraitTexture {
        @Min(-100)
        @Max(100)
        private Integer skinTexture;

        @Min(-100)
        @Max(100)
        private Integer surfaceTexture;

        @Min(-100)
        @Max(100)
        private Integer sharpness;
    }

    @Data
    public static class Camera {
        @NotNull
        @Min(0)
        @Max(359)
        private Integer yaw;

        @NotNull
        @Min(-90)
        @Max(90)
        private Integer pitch;

        @NotBlank
        @Pattern(regexp = "WIDE|MEDIUM|CLOSE")
        private String framing;
    }

    @Data
    public static class Style {
        @NotBlank
        @Pattern(regexp = "official|custom", flags = Pattern.Flag.CASE_INSENSITIVE)
        private String styleSource;

        @NotNull
        @Min(1)
        private Long styleAssetId;
    }

    @Data
    public static class Expand {
        @NotNull
        @Min(1)
        private Integer targetWidth;

        @NotNull
        @Min(1)
        private Integer targetHeight;

        @NotNull
        @Min(0)
        private Integer sourceX;

        @NotNull
        @Min(0)
        private Integer sourceY;
    }

    @Data
    public static class Lighting {
        @Min(-100)
        @Max(100)
        private Integer brightness;

        @Min(1000)
        @Max(20000)
        private Integer colorTemperature;

        @Min(0)
        @Max(359)
        private Integer keyLightAzimuth;

        @Min(-90)
        @Max(90)
        private Integer keyLightElevation;

        private Boolean rimLightEnabled;

        @Min(0)
        @Max(359)
        private Integer rimLightAzimuth;

        @Min(-90)
        @Max(90)
        private Integer rimLightElevation;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    public static class Video extends Base {
        @Size(max = 100000, message = "{validation.application_core.generation.dto.generation_requests.14}")
        private String prompt;

        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.38}")
        @Max(value = 3600, message = "{validation.application_core.generation.dto.generation_requests.39}")
        private Integer durationSeconds;

        @Size(max = 30, message = "{validation.application_core.generation.dto.generation_requests.40}")
        private String aspectRatio;

        private Boolean audio;
        private Boolean bgm;

        @Size(max = 30, message = "{validation.application_core.generation.dto.generation_requests.41}")
        private String audioType;

        @Size(max = 200, message = "{validation.application_core.generation.dto.generation_requests.42}")
        private String voiceId;

        @Size(max = 32, message = "{validation.application_core.generation.dto.generation_requests.16}")
        private List<@Valid ResourceReference> references = new ArrayList<>();

        @Size(max = 20, message = "{validation.application_core.generation.dto.generation_requests.17}")
        private List<@Valid CanvasTextReference> nodeReferences = new ArrayList<>();
    }

    @Data
    public static class Session {
        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.43}")
        private Long sessionId;

        @Size(max = 100, message = "{validation.application_core.generation.dto.generation_requests.44}")
        private String title;
    }

    @Data
    public static class CanvasNode {
        @NotBlank(message = "{validation.application_core.generation.dto.generation_requests.45}")
        @Size(max = 64, message = "{validation.application_core.generation.dto.generation_requests.46}")
        @Pattern(
                regexp = "[A-Za-z0-9_-]{1,64}",
                message = "{validation.application_core.generation.dto.generation_requests.47}")
        private String objectId;

        @NotNull(message = "{validation.application_core.generation.dto.generation_requests.48}")
        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.49}")
        private Long expectedVersion;

        @NotBlank(message = "{validation.application_core.generation.dto.generation_requests.50}")
        @Size(max = 64, message = "{validation.application_core.generation.dto.generation_requests.51}")
        private String editSessionId;

        @NotBlank(message = "{validation.application_core.generation.dto.generation_requests.52}")
        @Size(max = 128, message = "{validation.application_core.generation.dto.generation_requests.53}")
        private String lockToken;
    }

    @Data
    public static class CanvasTextReference {
        @NotBlank
        @Pattern(
                regexp = "[A-Za-z0-9_-]{1,64}",
                message = "{validation.application_core.generation.dto.generation_requests.54}")
        private String objectId;

        @NotNull
        @Min(1)
        private Long expectedVersion;

        @NotBlank
        @Pattern(
                regexp = "[\\p{L}\\p{N}_-]{1,32}",
                message = "{validation.application_core.generation.dto.generation_requests.55}")
        private String mention;

        @Min(0)
        private Integer selectionStart;

        @Min(0)
        private Integer selectionEnd;
    }

    @Data
    public static class Message {
        @NotBlank(message = "{validation.application_core.generation.dto.generation_requests.56}")
        @Pattern(
                regexp = "user|assistant|tool",
                flags = Pattern.Flag.CASE_INSENSITIVE,
                message = "{validation.application_core.generation.dto.generation_requests.57}")
        private String role;

        @Size(max = 100000, message = "{validation.application_core.generation.dto.generation_requests.58}")
        private String content;

        @Size(max = 32, message = "{validation.application_core.generation.dto.generation_requests.59}")
        private List<@Valid Part> parts = new ArrayList<>();

        @Size(max = 64, message = "{validation.application_core.generation.dto.generation_requests.60}")
        private String toolCallId;
    }

    @Data
    public static class Part {
        @NotBlank(message = "{validation.application_core.generation.dto.generation_requests.61}")
        @Pattern(
                regexp = "text|image|video|audio|document",
                flags = Pattern.Flag.CASE_INSENSITIVE,
                message = "{validation.application_core.generation.dto.generation_requests.62}")
        private String type;

        @Size(max = 100000, message = "{validation.application_core.generation.dto.generation_requests.63}")
        private String text;

        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.64}")
        private Long resourceId;

        @Size(max = 100, message = "{validation.application_core.generation.dto.generation_requests.65}")
        private String mimeType;

        @Size(max = 20, message = "{validation.application_core.generation.dto.generation_requests.66}")
        private String detail;

        @Size(max = 20, message = "{validation.application_core.generation.dto.generation_requests.67}")
        private String mediaResolution;

        @Min(value = 0, message = "{validation.application_core.generation.dto.generation_requests.68}")
        private Double fps;

        @Min(value = 0, message = "{validation.application_core.generation.dto.generation_requests.69}")
        private Double durationSeconds;

        @Min(value = 0, message = "{validation.application_core.generation.dto.generation_requests.70}")
        private Long sizeBytes;

        @Min(value = 0, message = "{validation.application_core.generation.dto.generation_requests.71}")
        private Integer pageCount;

        @Min(value = 0, message = "{validation.application_core.generation.dto.generation_requests.72}")
        private Integer width;

        @Min(value = 0, message = "{validation.application_core.generation.dto.generation_requests.73}")
        private Integer height;
    }

    @Data
    public static class ResourceReference {
        @NotNull(message = "{validation.application_core.generation.dto.generation_requests.74}")
        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.64}")
        private Long resourceId;

        @NotBlank(message = "{validation.application_core.generation.dto.generation_requests.75}")
        @Size(max = 32, message = "{validation.application_core.generation.dto.generation_requests.76}")
        @Pattern(
                regexp = "[\\p{L}\\p{N}_-]+",
                message = "{validation.application_core.generation.dto.generation_requests.55}")
        private String mention;

        @NotBlank(message = "{validation.application_core.generation.dto.generation_requests.77}")
        @Pattern(
                regexp = "REFERENCE|FIRST_FRAME|LAST_FRAME",
                flags = Pattern.Flag.CASE_INSENSITIVE,
                message = "{validation.application_core.generation.dto.generation_requests.78}")
        private String role;
    }

    @Data
    public static class HistoryQuery {
        @NotNull(message = "{validation.application_core.generation.dto.generation_requests.79}")
        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.43}")
        private Long sessionId;

        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.80}")
        private Long beforeSeq;

        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.81}")
        @Max(value = 100, message = "{validation.application_core.generation.dto.generation_requests.82}")
        private Integer limit = 20;
    }

    @Data
    public static class SessionListQuery {
        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.83}")
        private Integer pageNum = 1;

        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.81}")
        @Max(value = 100, message = "{validation.application_core.generation.dto.generation_requests.82}")
        private Integer pageSize = 20;
    }

    @Data
    public static class TaskStatusQuery {
        @NotNull(message = "{validation.application_core.generation.dto.generation_requests.84}")
        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.85}")
        private Long taskId;
    }
}
