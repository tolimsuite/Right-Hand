package cn.tolim.righthand.application.core.skill.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import lombok.EqualsAndHashCode;

public final class SkillPackageAdminRequests {
    private static final String SEMVER_PATTERN = "(?:0|[1-9][0-9]*)\\.(?:0|[1-9][0-9]*)\\.(?:0|[1-9][0-9]*)"
            + "(?:-(?:0|[1-9][0-9]*|[0-9]*[A-Za-z-][0-9A-Za-z-]*)"
            + "(?:\\.(?:0|[1-9][0-9]*|[0-9]*[A-Za-z-][0-9A-Za-z-]*))*)?"
            + "(?:\\+[0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*)?";

    private SkillPackageAdminRequests() {}

    public interface PublishReady {}

    @Data
    @Schema(description = "Skill ID 请求")
    public static class SkillRequest {
        @NotNull(message = "{validation.application_core.skill.dto.skill_package_admin_requests.1}")
        @Positive(message = "{validation.application_core.skill.dto.skill_package_admin_requests.2}")
        private Long skillId;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    @Schema(description = "Skill version pagination request")
    public static class VersionPageRequest extends SkillRequest {
        @NotNull(message = "{validation.application_core.skill.dto.skill_package_admin_requests.3}")
        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.83}")
        private Integer pageNum = 1;

        @NotNull(message = "{validation.application_core.skill.dto.skill_package_admin_requests.4}")
        @Min(value = 1, message = "{validation.application_core.skill.dto.skill_admin_requests.3}")
        @Max(value = 100, message = "{validation.application_core.skill.dto.skill_admin_requests.4}")
        private Integer pageSize = 20;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    @Schema(description = "Pagination request for selectable child Skills")
    public static class DependencySkillPageRequest extends SkillRequest {
        @Size(max = 100, message = "{validation.application_core.skill.dto.skill_package_admin_requests.5}")
        private String keyword;

        @NotNull(message = "{validation.application_core.skill.dto.skill_package_admin_requests.3}")
        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.83}")
        private Integer pageNum = 1;

        @NotNull(message = "{validation.application_core.skill.dto.skill_package_admin_requests.4}")
        @Min(value = 1, message = "{validation.application_core.skill.dto.skill_admin_requests.3}")
        @Max(value = 50, message = "{validation.application_core.skill.dto.skill_admin_requests.4}")
        private Integer pageSize = 20;
    }

    @Data
    @Schema(description = "Pagination request for optional sub-Skill versions")
    public static class DependencyVersionPageRequest {
        @NotNull(message = "{validation.application_core.skill.dto.skill_package_admin_requests.6}")
        @Positive(message = "{validation.application_core.skill.dto.skill_package_admin_requests.7}")
        private Long parentSkillId;

        @NotNull(message = "{validation.application_core.skill.dto.skill_package_admin_requests.8}")
        @Positive(message = "{validation.application_core.skill.dto.skill_package_admin_requests.9}")
        private Long childSkillId;

        @Size(max = 100, message = "{validation.application_core.skill.dto.skill_package_admin_requests.5}")
        private String keyword;

        @NotNull(message = "{validation.application_core.skill.dto.skill_package_admin_requests.3}")
        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.83}")
        private Integer pageNum = 1;

        @NotNull(message = "{validation.application_core.skill.dto.skill_package_admin_requests.4}")
        @Min(value = 1, message = "{validation.application_core.skill.dto.skill_admin_requests.3}")
        @Max(value = 100, message = "{validation.application_core.skill.dto.skill_admin_requests.4}")
        private Integer pageSize = 20;
    }

    @Data
    @Schema(description = "Batch request for labels of selected child Skill versions")
    public static class DependencyLabelRequest {
        @NotNull(message = "{validation.application_core.skill.dto.skill_package_admin_requests.6}")
        @Positive(message = "{validation.application_core.skill.dto.skill_package_admin_requests.7}")
        private Long parentSkillId;

        @NotNull(message = "{validation.application_core.skill.dto.skill_package_admin_requests.10}")
        @Size(min = 1, max = 16, message = "{validation.application_core.skill.dto.skill_package_admin_requests.11}")
        private List<
                        @NotNull(message = "{validation.application_core.skill.dto.skill_package_admin_requests.12}")
                        @Positive(message = "{validation.application_core.skill.dto.skill_package_admin_requests.13}")
                        Long>
                versionIds;
    }

    @Data
    @Schema(description = "Version ID request")
    public static class VersionRequest {
        @NotNull(message = "{validation.application_core.skill.dto.skill_package_admin_requests.14}")
        @Positive(message = "{validation.application_core.skill.dto.skill_package_admin_requests.15}")
        private Long id;
    }

    @Data
    @Schema(description = "Skill draft read request")
    public static class DraftRequest {
        @NotNull(message = "{validation.application_core.skill.dto.skill_package_admin_requests.1}")
        @Positive(message = "{validation.application_core.skill.dto.skill_package_admin_requests.2}")
        private Long skillId;

        @Schema(description = "When there is no draft being edited, generates a read-only draft seed from this version")
        @Positive(message = "{validation.application_core.skill.dto.skill_package_admin_requests.16}")
        private Long baseVersionId;
    }

    @Data
    @Schema(description = "Skill resource edit item")
    public static class ResourceItem {
        @NotBlank(message = "{validation.application_core.skill.dto.skill_package_admin_requests.17}")
        @Pattern(
                regexp = "[a-z0-9][a-z0-9._-]{0,99}",
                message = "{validation.application_core.skill.dto.skill_package_admin_requests.18}")
        private String resourceKey;

        @Schema(description = "Relative path within the package; only safe text paths under references/ are allowed")
        @Pattern(
                regexp = "references/[a-z0-9][a-z0-9._/-]{0,180}",
                message = "{validation.application_core.skill.dto.skill_package_admin_requests.19}")
        private String filePath;

        @Size(max = 30, message = "{validation.application_core.skill.dto.skill_package_admin_requests.20}")
        private String resourceType = "REFERENCE";

        @Size(max = 100, message = "{validation.application_core.skill.dto.skill_package_admin_requests.21}")
        private String mimeType = "text/markdown";

        @NotBlank(message = "{validation.application_core.skill.dto.skill_package_admin_requests.22}")
        @Size(max = 102400, message = "{validation.application_core.skill.dto.skill_package_admin_requests.23}")
        private String content;

        @Size(max = 8000, message = "{validation.application_core.skill.dto.skill_package_admin_requests.24}")
        private String routeJson = "{}";
    }

    @Data
    @Schema(description = "Pins the sub-Skill version relationship")
    public static class RelationItem {
        @NotBlank(message = "{validation.application_core.skill.dto.skill_package_admin_requests.25}")
        @Pattern(
                regexp = "[a-z0-9][a-z0-9._-]{0,63}",
                message = "{validation.application_core.skill.dto.skill_package_admin_requests.26}")
        private String relationKey;

        @NotNull(message = "{validation.application_core.skill.dto.skill_package_admin_requests.27}")
        @Positive(message = "{validation.application_core.skill.dto.skill_package_admin_requests.28}")
        private Long childSkillId;

        @NotNull(message = "{validation.application_core.skill.dto.skill_package_admin_requests.10}")
        @Positive(message = "{validation.application_core.skill.dto.skill_package_admin_requests.13}")
        private Long childVersionId;

        private Boolean requiredFlag = true;
    }

    @Data
    @Schema(description = "Skill 可执行包内容")
    public static class PackagePayload {
        @Schema(description = "Base version ID at the start of editing; may be empty if no current version exists")
        @Positive(message = "{validation.application_core.skill.dto.skill_package_admin_requests.16}")
        private Long baseVersionId;

        @NotNull(message = "{validation.application_core.skill.dto.skill_package_admin_requests.1}")
        @Positive(message = "{validation.application_core.skill.dto.skill_package_admin_requests.2}")
        private Long skillId;

        @Size(max = 100, message = "{validation.application_core.generation.dto.generation_requests.1}")
        private String modelCode;

        @Size(max = 100, message = "{validation.application_core.skill.dto.skill_package_admin_requests.29}")
        private String defaultModelCode;

        @Schema(
                description =
                        "Raw immutable model configuration for the version; known default/candidate fields are validated by the server")
        @Size(max = 8000, message = "{validation.application_core.skill.dto.skill_package_admin_requests.30}")
        private String modelConfigJson;

        @Size(max = 20, message = "{validation.application_core.skill.dto.skill_package_admin_requests.31}")
        private List<
                        @NotBlank(message = "{validation.application_core.skill.dto.skill_package_admin_requests.32}")
                        @Size(
                                max = 100,
                                message = "{validation.application_core.skill.dto.skill_package_admin_requests.33}")
                        String>
                selectableModelCodes = new ArrayList<>();

        @NotBlank(
                message = "{validation.application_core.skill.dto.skill_package_admin_requests.34}",
                groups = PublishReady.class)
        @Size(max = 100000, message = "{validation.application_core.generation.dto.generation_requests.14}")
        private String systemPrompt;

        @NotBlank(
                message = "{validation.application_core.skill.dto.skill_package_admin_requests.35}",
                groups = PublishReady.class)
        @Size(max = 100000, message = "{validation.application_core.skill.dto.skill_package_admin_requests.36}")
        private String skillMarkdown;

        @NotBlank(
                message = "{validation.application_core.skill.dto.skill_package_admin_requests.37}",
                groups = PublishReady.class)
        @Size(max = 100000, message = "{validation.application_core.skill.dto.skill_package_admin_requests.38}")
        private String inputSchemaJson;

        @NotBlank(
                message = "{validation.application_core.skill.dto.skill_package_admin_requests.39}",
                groups = PublishReady.class)
        @Size(max = 100000, message = "{validation.application_core.skill.dto.skill_package_admin_requests.40}")
        private String outputSchemaJson;

        @Size(max = 100000, message = "{validation.application_core.skill.dto.skill_package_admin_requests.41}")
        private String definitionJson;

        @NotNull(
                message = "{validation.application_core.skill.dto.skill_package_admin_requests.42}",
                groups = PublishReady.class)
        @Min(value = 1, message = "{validation.application_core.skill.dto.skill_package_admin_requests.43}")
        @Max(value = 1600000, message = "{validation.application_core.skill.dto.skill_package_admin_requests.44}")
        private Integer maxOutputTokens;

        @NotNull(
                message = "{validation.application_core.skill.dto.skill_package_admin_requests.45}",
                groups = PublishReady.class)
        @Min(value = 1024, message = "{validation.application_core.skill.dto.skill_package_admin_requests.46}")
        @Max(value = 1600000, message = "{validation.application_core.skill.dto.skill_package_admin_requests.47}")
        private Integer contextWindowTokens;

        @NotNull(
                message = "{validation.application_core.skill.dto.skill_package_admin_requests.48}",
                groups = PublishReady.class)
        @Min(value = 0, message = "{validation.application_core.skill.dto.skill_package_admin_requests.49}")
        @Max(value = 1600000, message = "{validation.application_core.skill.dto.skill_package_admin_requests.50}")
        private Integer safetyMarginTokens;

        @Valid
        @Size(max = 64, message = "{validation.application_core.skill.dto.skill_package_admin_requests.51}")
        private List<
                        @NotNull(message = "{validation.application_core.skill.dto.skill_package_admin_requests.52}")
                        ResourceItem>
                resources = new ArrayList<>();

        @Valid
        @Size(max = 16, message = "{validation.application_core.skill.dto.skill_package_admin_requests.53}")
        private List<
                        @NotNull(message = "{validation.application_core.skill.dto.skill_package_admin_requests.54}")
                        RelationItem>
                relations = new ArrayList<>();
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    @Schema(description = "Saves a Skill draft")
    public static class DraftSaveRequest extends PackagePayload {
        @Positive(message = "{validation.application_core.skill.dto.skill_package_admin_requests.55}")
        private Long draftId;

        @Size(max = 64, message = "{validation.application_core.skill.dto.skill_package_admin_requests.56}")
        @Pattern(
                regexp = "[0-9a-f]{64}",
                message = "{validation.application_core.skill.dto.skill_package_admin_requests.56}")
        private String draftDigest;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    @Schema(description = "Validates a Skill draft")
    public static class DraftValidateRequest extends PackagePayload {}

    @Data
    @Schema(description = "Publish Skill draft")
    public static class DraftPublishRequest {
        @NotNull(message = "{validation.application_core.skill.dto.skill_package_admin_requests.57}")
        @Positive(message = "{validation.application_core.skill.dto.skill_package_admin_requests.55}")
        private Long draftId;

        @NotBlank(message = "{validation.application_core.skill.dto.skill_package_admin_requests.58}")
        @Pattern(
                regexp = "[0-9a-f]{64}",
                message = "{validation.application_core.skill.dto.skill_package_admin_requests.56}")
        private String draftDigest;

        @NotBlank(message = "{validation.application_core.skill.dto.skill_package_admin_requests.59}")
        @Pattern(
                regexp = SEMVER_PATTERN,
                message = "{validation.application_core.skill.dto.skill_package_admin_requests.60}")
        @Size(max = 64, message = "{validation.application_core.skill.dto.skill_package_admin_requests.61}")
        private String versionCode;
    }

    @Data
    @Schema(description = "Discards a Skill draft")
    public static class DraftDiscardRequest {
        @NotNull(message = "{validation.application_core.skill.dto.skill_package_admin_requests.57}")
        @Positive(message = "{validation.application_core.skill.dto.skill_package_admin_requests.55}")
        private Long draftId;

        @NotBlank(message = "{validation.application_core.skill.dto.skill_package_admin_requests.58}")
        @Pattern(
                regexp = "[0-9a-f]{64}",
                message = "{validation.application_core.skill.dto.skill_package_admin_requests.56}")
        private String draftDigest;
    }

    @Data
    @Schema(description = "Switches the current Skill version")
    public static class VersionActivateRequest {
        @NotNull(message = "{validation.application_core.skill.dto.skill_package_admin_requests.1}")
        @Positive(message = "{validation.application_core.skill.dto.skill_package_admin_requests.2}")
        private Long skillId;

        @NotNull(message = "{validation.application_core.skill.dto.skill_package_admin_requests.14}")
        @Positive(message = "{validation.application_core.skill.dto.skill_package_admin_requests.15}")
        private Long versionId;

        @Schema(description = "Current version ID observed by the client; may be empty on first activation")
        @Positive(message = "{validation.application_core.skill.dto.skill_package_admin_requests.62}")
        private Long expectedCurrentVersionId;
    }
}
