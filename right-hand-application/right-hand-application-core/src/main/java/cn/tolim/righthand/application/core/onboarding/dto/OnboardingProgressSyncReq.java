package cn.tolim.righthand.application.core.onboarding.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Data;

@Data
public class OnboardingProgressSyncReq {

    @NotNull(message = "{validation.application_core.onboarding.dto.onboarding_progress_sync_req.1}")
    @Valid
    private List<OnboardingProgressReportReq> tours;
}
