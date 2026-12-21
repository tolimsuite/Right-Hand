package cn.tolim.righthand.consumer.business;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.onboarding.dto.*;
import cn.tolim.righthand.application.core.onboarding.service.IUserOnboardingService;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@Tag(
        name = "User onboarding progress",
        description = "Onboarding progress retrieval, reporting, synchronization, reset, and global switch")
@RestController
@RequestMapping(API_PATH + "/user/onboarding")
public class UserOnboardingController extends BaseController {

    @Resource
    private IUserOnboardingService onboardingService;

    @Operation(
            summary = "Gets onboarding progress",
            description =
                    "Returns full Tour progress and the global switch for the current signed-in user; returns an empty list on first visit")
    @PostMapping("/progress/get")
    public AjaxResult getProgress() {
        Long userId = getUserId();
        return success(onboardingService.getProgress(userId));
    }

    @Operation(
            summary = "Reports progress for a single Tour",
            description =
                    "Repeated calls with the same userId+tourId are treated as an UPSERT; conflicts are merged by clientUpdatedAt")
    @PostMapping("/progress/report")
    public AjaxResult report(@Valid @RequestBody OnboardingProgressReportReq req) {
        Long userId = getUserId();
        return success(onboardingService.report(userId, req));
    }

    @Operation(
            summary = "Synchronizes progress in bulk",
            description = "Merges conflicts item by item and returns the full snapshot")
    @PostMapping("/progress/sync")
    public AjaxResult sync(@Valid @RequestBody OnboardingProgressSyncReq req) {
        Long userId = getUserId();
        return success(onboardingService.sync(userId, req));
    }

    @Operation(
            summary = "Resets onboarding progress",
            description = "When tourIds is empty, resets all Tours; otherwise, resets only the specified Tours")
    @PostMapping("/progress/reset")
    public AjaxResult reset(@RequestBody(required = false) OnboardingProgressResetReq req) {
        Long userId = getUserId();
        return success(onboardingService.reset(userId, req));
    }

    @Operation(
            summary = "Globally disables or restores the onboarding guide",
            description =
                    "true = no longer show the onboarding guide automatically, false = restore automatic triggering")
    @PostMapping("/progress/dismiss")
    public AjaxResult dismiss(@Valid @RequestBody OnboardingProgressDismissReq req) {
        Long userId = getUserId();
        return success(onboardingService.dismiss(userId, req));
    }
}
