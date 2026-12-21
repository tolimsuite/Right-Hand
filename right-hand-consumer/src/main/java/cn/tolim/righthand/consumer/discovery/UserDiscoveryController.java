package cn.tolim.righthand.consumer.discovery;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.discovery.dto.DiscoveryDetailRequest;
import cn.tolim.righthand.application.core.discovery.dto.UserDiscoveryPageRequest;
import cn.tolim.righthand.application.core.discovery.dto.UserDiscoveryResubmitRequest;
import cn.tolim.righthand.application.core.discovery.dto.UserDiscoverySubmitRequest;
import cn.tolim.righthand.application.core.discovery.service.IDiscoveryMediaBusinessService;
import cn.tolim.righthand.application.core.discovery.vo.DiscoveryManageVO;
import cn.tolim.righthand.application.core.discovery.vo.DiscoveryPageResult;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/user/discovery")
@RequiredArgsConstructor
@Tag(
        name = "End-user discovery submissions",
        description = "Endpoints for user video submissions, status queries, resubmission, and deletion")
public class UserDiscoveryController {
    private final IDiscoveryMediaBusinessService discoveryMediaBusinessService;

    @PostMapping("/submit")
    @Operation(
            summary = "Submits a Discover video",
            description =
                    "Video only, and a cover is required; after submission, enters a separate pending review state")
    public AjaxResult submit(@Valid @RequestBody UserDiscoverySubmitRequest request) {
        Long id = discoveryMediaBusinessService.submitUser(
                request, SecurityUtils.getUserId(), SecurityUtils.getUsername());
        return AjaxResult.success(
                Messages.get("message.consumer.discovery.user_discovery_controller.1"), Map.of("id", id));
    }

    @PostMapping("/my/page")
    @Operation(
            summary = "Retrieves my Discover submissions with pagination",
            description = "Returns only the current user's submissions; does not expose backend reviewer accounts")
    public AjaxResult myPage(@Valid @RequestBody(required = false) UserDiscoveryPageRequest request) {
        DiscoveryPageResult<DiscoveryManageVO> page =
                discoveryMediaBusinessService.pageUser(request, SecurityUtils.getUserId());
        AjaxResult result = AjaxResult.success();
        result.put("total", page.getTotal());
        result.put("data", page.getData());
        return result;
    }

    @PostMapping("/my/detail")
    @Operation(
            summary = "Queries details of my Discover submission",
            description =
                    "Returns the moderation status, latest reason, and time; does not return management-reserved prompts")
    public AjaxResult myDetail(@Valid @RequestBody DiscoveryDetailRequest request) {
        return AjaxResult.success(discoveryMediaBusinessService.getUser(request.getId(), SecurityUtils.getUserId()));
    }

    @PostMapping("/resubmit")
    @Operation(
            summary = "Resubmits a Discover video",
            description =
                    "Only the user's own videos that were rejected or revoked can be resubmitted and returned to pending review")
    public AjaxResult resubmit(@Valid @RequestBody UserDiscoveryResubmitRequest request) {
        discoveryMediaBusinessService.resubmitUser(request, SecurityUtils.getUserId(), SecurityUtils.getUsername());
        return AjaxResult.success(Messages.get("message.consumer.discovery.user_discovery_controller.2"));
    }

    @PostMapping("/delete")
    @Operation(
            summary = "Deletes my Discover submission",
            description = "Deletes the caller's submission; public content immediately stops being displayed")
    public AjaxResult delete(@Valid @RequestBody DiscoveryDetailRequest request) {
        discoveryMediaBusinessService.deleteUser(
                request.getId(), SecurityUtils.getUserId(), SecurityUtils.getUsername());
        return AjaxResult.success(Messages.get("message.consumer.discovery.user_discovery_controller.3"));
    }
}
