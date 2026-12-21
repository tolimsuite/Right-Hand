package cn.tolim.righthand.consumer.asset.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.asset.dto.MergedAssetPageRequest;
import cn.tolim.righthand.application.core.asset.dto.UserComicAssetCreateRequest;
import cn.tolim.righthand.application.core.asset.dto.UserComicAssetDeleteRequest;
import cn.tolim.righthand.application.core.asset.dto.UserComicAssetDetailRequest;
import cn.tolim.righthand.application.core.asset.dto.UserComicAssetListRequest;
import cn.tolim.righthand.application.core.asset.dto.UserComicAssetUpdateRequest;
import cn.tolim.righthand.application.core.asset.service.IUserComicAssetService;
import cn.tolim.righthand.communal.annotation.Anonymous;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.satoken.LoginHelper;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import java.util.HashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/user/asset/custom")
@Tag(name = "End-user personal reference assets")
public class UserComicAssetController extends BaseController {

    @Resource
    private IUserComicAssetService userComicAssetService;

    @PostMapping("/create")
    public AjaxResult create(@Valid @RequestBody UserComicAssetCreateRequest request) {
        Long userId = SecurityUtils.getUserId();
        Long id = userComicAssetService.createAsset(request, userId);
        Map<String, Object> data = new HashMap<>();
        data.put("id", id);
        return AjaxResult.success(
                Messages.get("message.consumer.asset.controller.user_comic_asset_controller.1"), data);
    }

    @PostMapping("/list")
    public AjaxResult list(@RequestBody(required = false) UserComicAssetListRequest request) {
        Long userId = SecurityUtils.getUserId();
        Map<String, Object> data = userComicAssetService.listAsset(request, userId);
        return AjaxResult.success(Messages.get("message.consumer.asset.controller.asset_center_controller.1"), data);
    }

    @PostMapping("/page")
    @Anonymous
    @Operation(
            summary = "Paginates a merged query of personal and official assets",
            description =
                    "When signed out, returns only official assets; when signed in, returns personal assets, official recommendations, and official non-recommended items in that order; supports filtering by style category")
    public AjaxResult page(@RequestBody(required = false) MergedAssetPageRequest request) {
        Long userId = LoginHelper.getUserId();
        Map<String, Object> data = userComicAssetService.pageMergedAssets(request, userId);
        return AjaxResult.success(Messages.get("message.consumer.asset.controller.asset_center_controller.1"), data);
    }

    @PostMapping("/detail")
    public AjaxResult detail(@RequestBody(required = false) UserComicAssetDetailRequest request) {
        Long userId = SecurityUtils.getUserId();
        return AjaxResult.success(
                Messages.get("message.consumer.asset.controller.asset_center_controller.1"),
                userComicAssetService.detailAsset(request, userId));
    }

    @PostMapping("/update")
    public AjaxResult update(@RequestBody(required = false) UserComicAssetUpdateRequest request) {
        Long userId = SecurityUtils.getUserId();
        userComicAssetService.updateAsset(request, userId);
        return AjaxResult.success(
                Messages.get("message.consumer.asset.controller.user_comic_asset_controller.2"), true);
    }

    @PostMapping("/delete")
    public AjaxResult delete(@RequestBody(required = false) UserComicAssetDeleteRequest request) {
        Long userId = SecurityUtils.getUserId();
        userComicAssetService.deleteAsset(request, userId);
        return AjaxResult.success(
                Messages.get("message.consumer.asset.controller.user_comic_asset_controller.3"), true);
    }

    @PostMapping("/type/list")
    public AjaxResult typeList() {
        return AjaxResult.success(
                Messages.get("message.consumer.asset.controller.asset_center_controller.1"),
                userComicAssetService.listAllowedTypes());
    }
}
