package cn.tolim.righthand.application.core.onboarding.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Data;

@Data
public class OnboardingProgressSyncReq {

    @NotNull(message = "tours不能为空")
    @Valid
    private List<OnboardingProgressReportReq> tours;
}
