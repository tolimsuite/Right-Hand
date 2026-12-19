package cn.tolim.righthand.consumer.asset.controller;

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
@RequestMapping("/api/user/asset/custom")
@Tag(name = "C端个人参考素材")
public class UserComicAssetController extends BaseController {

    @Resource
    private IUserComicAssetService userComicAssetService;

    @PostMapping("/create")
    public AjaxResult create(@Valid @RequestBody UserComicAssetCreateRequest request) {
        Long userId = SecurityUtils.getUserId();
        Long id = userComicAssetService.createAsset(request, userId);
        Map<String, Object> data = new HashMap<>();
        data.put("id", id);
        return AjaxResult.success("创建成功", data);
    }

    @PostMapping("/list")
    public AjaxResult list(@RequestBody(required = false) UserComicAssetListRequest request) {
        Long userId = SecurityUtils.getUserId();
        Map<String, Object> data = userComicAssetService.listAsset(request, userId);
        return AjaxResult.success("查询成功", data);
    }

    @PostMapping("/page")
    @Anonymous
    @Operation(summary = "合并分页查询个人与官方素材", description = "未登录时仅返回官方素材；登录后按个人素材、官方推荐、官方非推荐顺序返回；支持风格分类筛选")
    public AjaxResult page(@RequestBody(required = false) MergedAssetPageRequest request) {
        Long userId = LoginHelper.getUserId();
        Map<String, Object> data = userComicAssetService.pageMergedAssets(request, userId);
        return AjaxResult.success("查询成功", data);
    }

    @PostMapping("/detail")
    public AjaxResult detail(@RequestBody(required = false) UserComicAssetDetailRequest request) {
        Long userId = SecurityUtils.getUserId();
        return AjaxResult.success("查询成功", userComicAssetService.detailAsset(request, userId));
    }

    @PostMapping("/update")
    public AjaxResult update(@RequestBody(required = false) UserComicAssetUpdateRequest request) {
        Long userId = SecurityUtils.getUserId();
        userComicAssetService.updateAsset(request, userId);
        return AjaxResult.success("修改成功", true);
    }

    @PostMapping("/delete")
    public AjaxResult delete(@RequestBody(required = false) UserComicAssetDeleteRequest request) {
        Long userId = SecurityUtils.getUserId();
        userComicAssetService.deleteAsset(request, userId);
        return AjaxResult.success("删除成功", true);
    }

    @PostMapping("/type/list")
    public AjaxResult typeList() {
        return AjaxResult.success("查询成功", userComicAssetService.listAllowedTypes());
    }
}
