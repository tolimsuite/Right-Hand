package cn.tolim.righthand.application.core.onboarding.dto;

import java.util.List;
import lombok.Data;

@Data
public class OnboardingProgressResetReq {
    private List<String> tourIds;
}
