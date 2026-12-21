package cn.tolim.righthand.consumer.asset.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.asset.center.dto.AssetCenterCategoryTreeRequest;
import cn.tolim.righthand.application.core.asset.center.dto.AssetCenterDetailRequest;
import cn.tolim.righthand.application.core.asset.center.dto.AssetCenterListRequest;
import cn.tolim.righthand.application.core.asset.center.service.IAssetCenterService;
import cn.tolim.righthand.application.core.asset.center.vo.AssetCenterDetailVO;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.annotation.Resource;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/user/asset/center")
public class AssetCenterController extends BaseController {

    @Resource
    private IAssetCenterService assetCenterService;

    @PostMapping("/category/tree")
    public AjaxResult categoryTree(@RequestBody(required = false) AssetCenterCategoryTreeRequest request) {
        Long userId = SecurityUtils.getUserId();
        Map<String, Object> data = assetCenterService.categoryTree(request, userId);
        return AjaxResult.success(Messages.get("message.consumer.asset.controller.asset_center_controller.1"), data);
    }

    @PostMapping("/list")
    public AjaxResult list(@RequestBody(required = false) AssetCenterListRequest request) {
        Long userId = SecurityUtils.getUserId();
        Map<String, Object> data = assetCenterService.listAssets(request, userId);
        return AjaxResult.success(Messages.get("message.consumer.asset.controller.asset_center_controller.1"), data);
    }

    @PostMapping("/detail")
    public AjaxResult detail(@RequestBody(required = false) AssetCenterDetailRequest request) {
        Long userId = SecurityUtils.getUserId();
        AssetCenterDetailVO data = assetCenterService.detail(request, userId);
        return AjaxResult.success(Messages.get("message.consumer.asset.controller.asset_center_controller.1"), data);
    }
}
