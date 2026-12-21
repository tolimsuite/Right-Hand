package cn.tolim.righthand.application.core.skill.dto;

import cn.tolim.righthand.application.core.assistant.skill.AssistantSkillBudgetEnvelope;
import cn.tolim.righthand.application.core.runtime.assistant.admission.RuntimeOperationSubmissionClaim;
import com.alibaba.fastjson2.annotation.JSONField;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Data;

public final class SkillInvocationRequests {
    private SkillInvocationRequests() {}

    @Data
    @Schema(description = "Unified Skill invocation")
    public static class InvokeRequest {
        @JsonIgnore
        @JSONField(serialize = false, deserialize = false)
        @Schema(hidden = true)
        private transient AssistantSkillBudgetEnvelope assistantBudgetEnvelope;

        @JsonIgnore
        @JSONField(serialize = false, deserialize = false)
        @Schema(hidden = true)
        private transient RuntimeOperationSubmissionClaim assistantSubmissionClaim;

        @NotBlank(message = "{validation.application_core.skill.dto.skill_admin_requests.1}")
        @Size(max = 64, message = "{validation.application_core.skill.dto.skill_invocation_requests.1}")
        private String skillCode;

        @Size(max = 100, message = "{validation.application_core.generation.dto.generation_requests.1}")
        private String modelCode;

        @NotBlank(message = "{validation.application_core.generation.dto.generation_requests.10}")
        @Size(max = 64, message = "{validation.application_core.generation.dto.generation_requests.11}")
        @Pattern(
                regexp = "[A-Za-z0-9._:-]+",
                message = "{validation.application_core.generation.dto.generation_requests.12}")
        private String idempotencyKey;

        private Boolean force;

        @NotNull(message = "{validation.application_core.skill.dto.skill_invocation_requests.2}")
        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.7}")
        private Long projectId;

        @Min(value = 0, message = "{validation.application_core.generation.dto.generation_requests.8}")
        private Long episodeId;

        @Min(value = 1, message = "{validation.application_core.skill.dto.skill_invocation_requests.3}")
        private Long parentRunId;

        @Size(max = 100000, message = "{validation.application_core.skill.dto.skill_invocation_requests.4}")
        private String prompt;

        @Size(max = 30, message = "{validation.application_core.skill.dto.skill_invocation_requests.5}")
        private String operation = "AUTO";

        @Size(max = 20, message = "{validation.application_core.skill.dto.skill_invocation_requests.6}")
        private String qualityMode = "AUTO";

        @Size(max = 2000, message = "{validation.application_core.skill.dto.skill_invocation_requests.7}")
        private String style;

        @Size(max = 100, message = "{validation.application_core.skill.dto.skill_invocation_requests.8}")
        private String genre;

        @Size(max = 30, message = "{validation.application_core.skill.dto.skill_invocation_requests.9}")
        private String language;

        @Min(value = 1, message = "{validation.application_core.skill.dto.skill_invocation_requests.10}")
        @Max(value = 21600, message = "{validation.application_core.skill.dto.skill_invocation_requests.11}")
        private Integer targetDurationSeconds;

        @Valid
        @Size(max = 20, message = "{validation.application_core.skill.dto.skill_invocation_requests.12}")
        private List<ReferenceItem> references;
    }

    @Data
    public static class ReferenceItem {
        @NotBlank(message = "{validation.application_core.skill.dto.skill_invocation_requests.13}")
        @Pattern(
                regexp = "TEXT|PROJECT_ASSET",
                message = "{validation.application_core.skill.dto.skill_invocation_requests.14}")
        private String referenceType;

        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.64}")
        private Long resourceId;

        @Size(max = 20000, message = "{validation.application_core.skill.dto.skill_invocation_requests.15}")
        private String text;

        @Size(max = 2000, message = "{validation.application_core.skill.dto.skill_invocation_requests.16}")
        private String contextBefore;

        @Size(max = 2000, message = "{validation.application_core.skill.dto.skill_invocation_requests.17}")
        private String contextAfter;

        @Size(max = 100, message = "{validation.application_core.skill.dto.skill_invocation_requests.18}")
        private String selectionId;

        @Min(value = 1, message = "{validation.application_core.skill.dto.skill_invocation_requests.19}")
        private Integer lineNumber;

        @Min(value = 0, message = "{validation.application_core.skill.dto.skill_invocation_requests.20}")
        private Integer charStart;

        @Min(value = 1, message = "{validation.application_core.skill.dto.skill_invocation_requests.21}")
        private Integer charEnd;

        @Size(max = 100, message = "{validation.application_core.skill.dto.skill_invocation_requests.22}")
        private String documentVersion;
    }

    @Data
    @Schema(description = "Answers dynamic Skill questions")
    public static class RespondRequest {
        @NotNull(message = "{validation.application_core.skill.dto.skill_invocation_requests.23}")
        private Long runId;

        @NotNull(message = "{validation.application_core.skill.dto.skill_invocation_requests.24}")
        private Long requestId;

        @NotBlank(message = "{validation.application_core.skill.dto.skill_invocation_requests.25}")
        @Size(max = 64, message = "{validation.application_core.skill.dto.skill_invocation_requests.26}")
        @Pattern(
                regexp = "[A-Za-z0-9._:-]+",
                message = "{validation.application_core.skill.dto.skill_invocation_requests.27}")
        private String responseKey;

        @NotBlank(message = "{validation.application_core.skill.dto.skill_invocation_requests.28}")
        @Size(max = 64, message = "{validation.application_core.skill.dto.skill_invocation_requests.29}")
        private String contextVersion;

        @NotBlank(message = "{validation.application_core.skill.dto.skill_invocation_requests.30}")
        @Size(max = 64, message = "{validation.application_core.skill.dto.skill_invocation_requests.31}")
        private String schemaDigest;

        @Valid
        @Size(max = 4, message = "{validation.application_core.skill.dto.skill_invocation_requests.32}")
        private List<AnswerItem> answers;

        @Size(max = 20000, message = "{validation.application_core.skill.dto.skill_invocation_requests.33}")
        private String naturalLanguageAnswer;
    }

    @Data
    public static class AnswerItem {
        @NotBlank(message = "{validation.application_core.skill.dto.skill_invocation_requests.34}")
        @Size(max = 64, message = "{validation.application_core.skill.dto.skill_invocation_requests.35}")
        private String questionId;

        @NotBlank(message = "{validation.application_core.skill.dto.skill_invocation_requests.36}")
        @Size(max = 64, message = "{validation.application_core.skill.dto.skill_invocation_requests.37}")
        private String field;

        @NotNull(message = "{validation.application_core.skill.dto.skill_invocation_requests.38}")
        private Object value;
    }

    @Data
    public static class RunRequest {
        @NotNull(message = "{validation.application_core.skill.dto.skill_invocation_requests.23}")
        private Long runId;
    }

    @Data
    public static class HistoryRequest {
        @NotNull(message = "{validation.application_core.skill.dto.skill_invocation_requests.2}")
        @Min(value = 1, message = "{validation.application_core.generation.dto.generation_requests.7}")
        private Long projectId;

        @Min(value = 0, message = "{validation.application_core.generation.dto.generation_requests.8}")
        private Long episodeId;

        @NotBlank(message = "{validation.application_core.skill.dto.skill_admin_requests.1}")
        @Size(max = 64, message = "{validation.application_core.skill.dto.skill_invocation_requests.1}")
        private String skillCode;

        @Min(value = 1, message = "{validation.application_core.skill.dto.skill_invocation_requests.39}")
        private Long beforeRunId;

        @Min(value = 1, message = "{validation.application_core.skill.dto.skill_admin_requests.3}")
        @Max(value = 50, message = "{validation.application_core.skill.dto.skill_admin_requests.4}")
        private Integer pageSize = 30;
    }

    @Data
    public static class EventPageRequest {
        @NotNull(message = "{validation.application_core.skill.dto.skill_invocation_requests.23}")
        private Long runId;

        @Min(value = 0, message = "{validation.application_core.skill.dto.skill_invocation_requests.40}")
        private Long afterSeq = 0L;

        @Min(value = 1, message = "{validation.application_core.skill.dto.skill_admin_requests.3}")
        @Max(value = 200, message = "{validation.application_core.skill.dto.skill_admin_requests.4}")
        private Integer pageSize = 100;
    }
}
