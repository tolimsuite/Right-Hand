package cn.tolim.righthand.application.core.skill.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

public final class SkillAdminRequests {
    private SkillAdminRequests() {}

    @Data
    @Schema(description = "Empty request")
    public static class EmptyRequest {}

    @Data
    @Schema(description = "Create the stable Skill identity; then edit the draft and publish a version")
    public static class CreateRequest {
        @Schema(
                description =
                        "Skill code: 2-64 characters, starting with a lowercase letter and containing only lowercase letters, digits, and underscores",
                example = "storyboard_image")
        @NotBlank(message = "{validation.application_core.skill.dto.skill_admin_requests.1}")
        @Pattern(
                regexp = "[a-z][a-z0-9_]{1,63}",
                message = "{validation.application_core.skill.dto.skill_admin_requests.2}")
        private String skillCode;

        @NotBlank
        @Size(max = 100)
        private String name;

        @Size(max = 1000)
        private String description;

        @Size(max = 500)
        private String iconUrl;

        @Pattern(regexp = "PUBLIC|PRIVATE")
        private String visibility = "PRIVATE";

        @Pattern(regexp = "ENTRYPOINT|INTERNAL")
        private String invocationScope = "ENTRYPOINT";

        private Boolean cacheToDisk = false;

        @Positive
        private Long templateVersionId;
    }

    @Data
    @Schema(description = "Skill management pagination request")
    public static class PageRequest {
        @Positive
        private Long skillId;

        private Boolean includeDeleted;

        @Schema(description = "Page number", example = "1")
        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.83}")
        private Integer pageNum = 1;

        @Schema(description = "Page size", example = "20")
        @Min(value = 1, message = "{validation.application_core.skill.dto.skill_admin_requests.3}")
        @Max(value = 100, message = "{validation.application_core.skill.dto.skill_admin_requests.4}")
        private Integer pageSize = 20;

        @Schema(description = "Name or code keyword")
        private String keyword;

        @Schema(description = "Status: 0 enabled, 1 disabled")
        private String status;

        @Pattern(regexp = "PLATFORM|USER", message = "{validation.application_core.skill.dto.skill_admin_requests.5}")
        private String ownerType;

        @Positive(message = "{validation.application_core.skill.dto.skill_admin_requests.6}")
        private Long ownerUserId;

        @Pattern(regexp = "PUBLIC|PRIVATE", message = "{validation.application_core.skill.dto.skill_admin_requests.7}")
        private String visibility;

        @Pattern(
                regexp = "ENTRYPOINT|INTERNAL",
                message = "{validation.application_core.skill.dto.skill_admin_requests.8}")
        private String invocationScope;

        private Boolean cacheToDisk;
    }

    @Data
    @Schema(description = "ID request")
    public static class DetailRequest {
        @Schema(description = "Skill or Run ID", example = "1")
        @NotNull(message = "{validation.application_core.skill.dto.skill_admin_requests.9}")
        private Long id;
    }

    @Data
    @Schema(description = "Saves the stable Skill identity")
    public static class IdentitySaveRequest {
        @NotNull(message = "{validation.application_core.skill.dto.skill_admin_requests.9}")
        @Positive(message = "{validation.application_core.skill.dto.skill_admin_requests.10}")
        private Long id;

        @NotBlank(message = "{validation.application_core.skill.dto.skill_admin_requests.11}")
        @Size(max = 100, message = "{validation.application_core.asset.audio.dto.reference_audio_rename_request.2}")
        private String name;

        @Size(max = 1000, message = "{validation.application_core.skill.dto.skill_admin_requests.12}")
        private String description;

        @Size(max = 2000, message = "{validation.application_core.skill.dto.skill_admin_requests.13}")
        private String capabilityDescription;

        @Size(max = 500, message = "{validation.application_core.skill.dto.skill_admin_requests.14}")
        private String iconUrl;

        @NotBlank(message = "{validation.application_core.skill.dto.skill_admin_requests.15}")
        private String status;

        @Pattern(regexp = "PUBLIC|PRIVATE", message = "{validation.application_core.skill.dto.skill_admin_requests.7}")
        private String visibility;

        @Pattern(
                regexp = "ENTRYPOINT|INTERNAL",
                message = "{validation.application_core.skill.dto.skill_admin_requests.8}")
        private String invocationScope;

        private Boolean cacheToDisk;
    }

    @Data
    @Schema(description = "Skill status request")
    public static class StatusRequest {
        @Schema(description = "Skill ID")
        @NotNull(message = "{validation.application_core.skill.dto.skill_admin_requests.9}")
        private Long id;

        @Schema(description = "Status: 0 enabled, 1 disabled")
        @NotBlank(message = "{validation.application_core.skill.dto.skill_admin_requests.15}")
        private String status;
    }

    @Data
    @Schema(description = "Global configuration for public Skill publishing")
    public static class PublicationSettingsRequest {
        @NotNull(message = "{validation.application_core.skill.dto.skill_admin_requests.16}")
        private Boolean allowUserPublicSkills;
    }

    @Data
    @Schema(description = "Administrator withdraws a user's public Skill")
    public static class ModerateUnpublishRequest {
        @NotNull(message = "{validation.application_core.skill.dto.skill_admin_requests.9}")
        @Positive(message = "{validation.application_core.skill.dto.skill_admin_requests.10}")
        private Long id;

        @NotBlank(message = "{validation.application_core.skill.dto.skill_admin_requests.17}")
        @Size(max = 500, message = "{validation.application_core.skill.dto.skill_admin_requests.18}")
        private String reason;
    }

    @Data
    @Schema(description = "Pagination request for Run audit logs")
    public static class RunPageRequest {
        @Schema(description = "Page number")
        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.83}")
        private Integer pageNum = 1;

        @Schema(description = "Page size")
        @Min(value = 1, message = "{validation.application_core.skill.dto.skill_admin_requests.3}")
        @Max(value = 100, message = "{validation.application_core.skill.dto.skill_admin_requests.4}")
        private Integer pageSize = 20;

        @Schema(description = "Skill ID filter")
        private Long skillId;

        @Schema(description = "User ID filter")
        private Long userId;

        @Schema(description = "Run status filter")
        private String status;
    }
}
