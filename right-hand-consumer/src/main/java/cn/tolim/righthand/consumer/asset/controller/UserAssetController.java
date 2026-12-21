package cn.tolim.righthand.consumer.asset.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.asset.dto.OfficialAssetQueryRequest;
import cn.tolim.righthand.application.core.asset.service.IUserAssetBusinessService;
import cn.tolim.righthand.application.core.asset.vo.OfficialAssetVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicAsset;
import cn.tolim.righthand.communal.annotation.Anonymous;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/user/asset")
@Tag(name = "Consumer-facing official assets")
public class UserAssetController extends BaseController {
    @Resource
    private IUserAssetBusinessService userAssetBusinessService;

    @PostMapping("/official/query")
    @Operation(
            summary = "Queries official assets",
            description =
                    "Supports filtering by type, name, and style category; recommended styles come first with stable sorting")
    public AjaxResult officialQuery(@RequestBody(required = false) OfficialAssetQueryRequest request) {
        List<RightHandComicAsset> list = userAssetBusinessService.queryOfficialAssetList(request);
        return success(list.stream().map(this::convertToOfficialVO).toList());
    }

    private OfficialAssetVO convertToOfficialVO(RightHandComicAsset asset) {
        return OfficialAssetVO.builder()
                .id(asset.getId())
                .assetType(asset.getAssetType())
                .assetName(asset.getAssetName())
                .promptText(asset.getPromptText())
                .imageUrl(asset.getImageUrl())
                .categories(asset.getCategories())
                .isRecommended(Boolean.TRUE.equals(asset.getIsRecommended()))
                .sortOrder(asset.getSortOrder())
                .build();
    }

    @PostMapping("/style/category/list")
    @Anonymous
    @Operation(
            summary = "Query style categories",
            description =
                    "Returns a stable code and Chinese label; the first entry, all, is a virtual category representing all categories")
    public AjaxResult styleCategoryList() {
        return success(userAssetBusinessService.listStyleCategoryOptions());
    }
}
