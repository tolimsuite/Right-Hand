package cn.tolim.righthand.application.core.onboarding.service;

import cn.tolim.righthand.application.core.onboarding.dto.*;

public interface IUserOnboardingService {

    OnboardingProgressVO getProgress(Long userId);

    OnboardingReportResultVO report(Long userId, OnboardingProgressReportReq req);

    OnboardingProgressVO sync(Long userId, OnboardingProgressSyncReq req);

    OnboardingProgressVO reset(Long userId, OnboardingProgressResetReq req);

    OnboardingProgressVO dismiss(Long userId, OnboardingProgressDismissReq req);
}
