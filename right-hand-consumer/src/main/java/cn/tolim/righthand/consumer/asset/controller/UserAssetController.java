package cn.tolim.righthand.consumer.asset.controller;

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
@RequestMapping("/api/user/asset")
@Tag(name = "C端官方素材")
public class UserAssetController extends BaseController {
    @Resource
    private IUserAssetBusinessService userAssetBusinessService;

    @PostMapping("/official/query")
    @Operation(summary = "查询官方素材", description = "支持类型、名称与风格分类筛选；推荐风格优先并稳定排序")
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
    @Operation(summary = "查询风格分类", description = "返回稳定code与中文label，首项all为虚拟全部分类")
    public AjaxResult styleCategoryList() {
        return success(userAssetBusinessService.listStyleCategoryOptions());
    }
}
