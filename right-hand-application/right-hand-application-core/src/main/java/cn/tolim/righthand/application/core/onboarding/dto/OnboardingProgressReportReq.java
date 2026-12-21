package cn.tolim.righthand.application.core.onboarding.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class OnboardingProgressReportReq {

    @NotBlank(message = "{validation.application_core.onboarding.dto.onboarding_progress_report_req.1}")
    private String tourId;

    @NotBlank(message = "{validation.application_core.onboarding.dto.onboarding_progress_report_req.2}")
    private String status;

    @NotNull(message = "{validation.application_core.onboarding.dto.onboarding_progress_report_req.3}")
    @Min(value = 1, message = "{validation.application_core.onboarding.dto.onboarding_progress_report_req.4}")
    private Integer tourVersion;

    private String lastStepId;

    @NotBlank(message = "{validation.application_core.onboarding.dto.onboarding_progress_report_req.5}")
    private String clientUpdatedAt;
}
