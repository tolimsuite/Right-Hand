package cn.tolim.righthand.application.core.onboarding.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class OnboardingProgressDismissReq {
    @NotNull(message = "{validation.application_core.onboarding.dto.onboarding_progress_dismiss_req.1}")
    private Boolean dismissed;
}
