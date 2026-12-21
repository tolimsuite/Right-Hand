package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.discovery.dto.AdminDiscoveryPageRequest;
import cn.tolim.righthand.application.core.discovery.dto.AdminDiscoveryReviewRequest;
import cn.tolim.righthand.application.core.discovery.dto.AdminDiscoverySaveRequest;
import cn.tolim.righthand.application.core.discovery.dto.AdminDiscoveryUpdateRequest;
import cn.tolim.righthand.application.core.discovery.dto.DiscoveryDetailRequest;
import cn.tolim.righthand.application.core.discovery.service.IDiscoveryMediaBusinessService;
import cn.tolim.righthand.application.core.discovery.vo.DiscoveryManageVO;
import cn.tolim.righthand.application.core.discovery.vo.DiscoveryPageResult;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/discovery")
@RequiredArgsConstructor
@Tag(
        name = "Discover content management",
        description =
                "Manages discovery content placement and independent submission review; does not participate in project workflow review")
public class RightHandDiscoveryController {
    private final IDiscoveryMediaBusinessService discoveryMediaBusinessService;

    @PreAuthorize("@ss.hasPermi('commercial:discovery:list')")
    @PostMapping("/list")
    @Operation(
            summary = "Paginated query of discovery content",
            description =
                    "Filters by name, media type, source, and moderation status; the list does not return prompts")
    public AjaxResult list(@Valid @RequestBody(required = false) AdminDiscoveryPageRequest request) {
        DiscoveryPageResult<DiscoveryManageVO> page = discoveryMediaBusinessService.pageAdmin(request);
        AjaxResult result = AjaxResult.success();
        result.put("total", page.getTotal());
        result.put("data", page.getData());
        return result;
    }

    @PreAuthorize("@ss.hasPermi('commercial:discovery:query')")
    @PostMapping("/detail")
    @Operation(
            summary = "Query discovery content details",
            description =
                    "Returns management fields, reserved prompts, and separate moderation operation records in reverse chronological order; admin only")
    public AjaxResult detail(@Valid @RequestBody DiscoveryDetailRequest request) {
        return AjaxResult.success(discoveryMediaBusinessService.getAdmin(request.getId()));
    }

    @PreAuthorize("@ss.hasPermi('commercial:discovery:add')")
    @Log(title = "发现内容", businessType = BusinessType.INSERT)
    @PostMapping("/add")
    @Operation(
            summary = "Adds and publishes discovery content",
            description = "Admins can add images or videos; videos must have a cover, and images reuse the cover field")
    public AjaxResult add(@Valid @RequestBody AdminDiscoverySaveRequest request) {
        Long id = discoveryMediaBusinessService.createAdmin(
                request, SecurityUtils.getUserId(), SecurityUtils.getUsername());
        return AjaxResult.success(
                Messages.get("message.mgt.platform.controller.right_hand_discovery_controller.1"), Map.of("id", id));
    }

    @PreAuthorize("@ss.hasPermi('commercial:discovery:edit')")
    @Log(title = "发现内容", businessType = BusinessType.UPDATE)
    @PostMapping("/edit")
    @Operation(
            summary = "Edit discovery content",
            description =
                    "Admin edits take effect immediately and are recorded in the operation log without changing the current review status")
    public AjaxResult edit(@Valid @RequestBody AdminDiscoveryUpdateRequest request) {
        discoveryMediaBusinessService.updateAdmin(request, SecurityUtils.getUserId(), SecurityUtils.getUsername());
        return AjaxResult.success(Messages.get("message.consumer.asset.controller.user_comic_asset_controller.2"));
    }

    @PreAuthorize("@ss.hasPermi('commercial:discovery:review')")
    @Log(title = "发现投稿审核", businessType = BusinessType.UPDATE)
    @PostMapping("/review")
    @Operation(
            summary = "Review or restore discovery content",
            description =
                    "Supports approve, reject, and revoke; reject and revoke reasons are required; admin-created content can be re-published after revocation")
    public AjaxResult review(@Valid @RequestBody AdminDiscoveryReviewRequest request) {
        discoveryMediaBusinessService.reviewAdmin(request, SecurityUtils.getUserId(), SecurityUtils.getUsername());
        return AjaxResult.success(Messages.get("message.consumer.rps.user_task_controller.2"));
    }

    @PreAuthorize("@ss.hasPermi('commercial:discovery:remove')")
    @Log(title = "发现内容", businessType = BusinessType.DELETE)
    @PostMapping("/remove")
    @Operation(
            summary = "Deletes discovery content",
            description = "Soft-deletes and immediately stops public display, while writing an operation record")
    public AjaxResult remove(@Valid @RequestBody DiscoveryDetailRequest request) {
        discoveryMediaBusinessService.deleteAdmin(
                request.getId(), SecurityUtils.getUserId(), SecurityUtils.getUsername());
        return AjaxResult.success(Messages.get("message.consumer.asset.controller.user_comic_asset_controller.3"));
    }
}
