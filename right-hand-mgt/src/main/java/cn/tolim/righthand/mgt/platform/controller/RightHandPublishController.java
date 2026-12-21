package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.platform.domain.vo.RightHandPublishItemVo;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandPublishUserVo;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandPublishWhitelistVo;
import cn.tolim.righthand.application.core.publish.dto.AdminPublishActionRequest;
import cn.tolim.righthand.application.core.publish.dto.AdminPublishListRequest;
import cn.tolim.righthand.application.core.publish.dto.AdminPublishPermissionRequest;
import cn.tolim.righthand.application.core.publish.dto.AdminPublishUserSearchRequest;
import cn.tolim.righthand.application.core.publish.dto.AdminWhitelistAddRequest;
import cn.tolim.righthand.application.core.publish.dto.AdminWhitelistQueryRequest;
import cn.tolim.righthand.application.core.publish.dto.AdminWhitelistRemoveRequest;
import cn.tolim.righthand.application.core.publish.service.IAdminPublishBusinessService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/publish")
public class RightHandPublishController extends BaseController {
    @Resource
    private IAdminPublishBusinessService adminPublishBusinessService;

    @PreAuthorize("@ss.hasPermi('right-hand:publish:list')")
    @PostMapping("/list")
    public AjaxResult list(@RequestBody AdminPublishListRequest request) {
        PageHelper.startPage(request.resolvePageNum(), request.resolvePageSize());
        List<RightHandPublishItemVo> list = adminPublishBusinessService.selectPublishList(request);
        return buildPageResult(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:publish:edit')")
    @Log(title = "作品上架", businessType = BusinessType.UPDATE)
    @PostMapping("/online")
    public AjaxResult online(@Valid @RequestBody AdminPublishActionRequest request) {
        adminPublishBusinessService.forceOnline(request, SecurityUtils.getUsername());
        return AjaxResult.success(Messages.get("message.mgt.platform.controller.right_hand_publish_controller.1"));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:publish:edit')")
    @Log(title = "作品下架", businessType = BusinessType.UPDATE)
    @PostMapping("/offline")
    public AjaxResult offline(@Valid @RequestBody AdminPublishActionRequest request) {
        adminPublishBusinessService.forceOffline(request, SecurityUtils.getUsername());
        return AjaxResult.success(Messages.get("message.mgt.platform.controller.right_hand_publish_controller.2"));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:publish:edit')")
    @Log(title = "审核回撤", businessType = BusinessType.UPDATE)
    @PostMapping("/revoke")
    public AjaxResult revoke(@Valid @RequestBody AdminPublishActionRequest request) {
        adminPublishBusinessService.revokeAudit(request, SecurityUtils.getUsername());
        return AjaxResult.success(Messages.get("message.mgt.platform.controller.right_hand_publish_controller.3"));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:publish:whitelist')")
    @PostMapping("/whitelist/list")
    public AjaxResult whitelistList(@RequestBody AdminWhitelistQueryRequest request) {
        PageHelper.startPage(request.resolvePageNum(), request.resolvePageSize());
        List<RightHandPublishWhitelistVo> list = adminPublishBusinessService.selectWhitelist(request);
        return buildPageResult(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:publish:whitelist')")
    @Log(title = "发布白名单添加", businessType = BusinessType.INSERT)
    @PostMapping("/whitelist/add")
    public AjaxResult whitelistAdd(@Valid @RequestBody AdminWhitelistAddRequest request) {
        adminPublishBusinessService.addWhitelist(request, SecurityUtils.getUsername());
        return AjaxResult.success(Messages.get("message.mgt.platform.controller.right_hand_publish_controller.4"));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:publish:whitelist')")
    @Log(title = "发布白名单移除", businessType = BusinessType.DELETE)
    @PostMapping("/whitelist/remove")
    public AjaxResult whitelistRemove(@Valid @RequestBody AdminWhitelistRemoveRequest request) {
        adminPublishBusinessService.removeWhitelist(request, SecurityUtils.getUsername());
        return AjaxResult.success(Messages.get("message.mgt.platform.controller.right_hand_publish_controller.5"));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:publish:query')")
    @PostMapping("/user/search")
    public AjaxResult userSearch(@Valid @RequestBody AdminPublishUserSearchRequest request) {
        List<RightHandPublishUserVo> list = adminPublishBusinessService.searchUsers(request);
        return AjaxResult.success(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:publish:edit')")
    @Log(title = "用户发布权限设置", businessType = BusinessType.UPDATE)
    @PostMapping("/user/permission")
    public AjaxResult userPermission(@Valid @RequestBody AdminPublishPermissionRequest request) {
        adminPublishBusinessService.setUserPublishPermission(request, SecurityUtils.getUsername());
        return AjaxResult.success(Messages.get("message.mgt.platform.controller.right_hand_publish_controller.6"));
    }

    private AjaxResult buildPageResult(List<?> list) {
        AjaxResult result = AjaxResult.success();
        result.put("total", new PageInfo<>(list).getTotal());
        result.put("data", list);
        return result;
    }
}
