package cn.tolim.righthand.consumer.discovery;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.discovery.dto.DiscoveryDetailRequest;
import cn.tolim.righthand.application.core.discovery.dto.DiscoveryPageRequest;
import cn.tolim.righthand.application.core.discovery.service.IDiscoveryMediaBusinessService;
import cn.tolim.righthand.application.core.discovery.vo.DiscoveryPageResult;
import cn.tolim.righthand.application.core.discovery.vo.DiscoveryPublicVO;
import cn.tolim.righthand.communal.annotation.Anonymous;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/public/discovery")
@RequiredArgsConstructor
@Tag(
        name = "Public Discover content",
        description = "Discover masonry feed and detail endpoints that do not require login")
public class PublicDiscoveryController {
    private final IDiscoveryMediaBusinessService discoveryMediaBusinessService;

    @Anonymous
    @PostMapping("/page")
    @Operation(
            summary = "Paginates publicly discoverable content",
            description =
                    "No login required; returns approved and enabled public content regardless of publication source; pagination fields are at the top level of the response")
    public AjaxResult page(@Valid @RequestBody(required = false) DiscoveryPageRequest request) {
        DiscoveryPageResult<DiscoveryPublicVO> page = discoveryMediaBusinessService.pagePublic(request);
        AjaxResult result = AjaxResult.success();
        result.put("total", page.getTotal());
        result.put("data", page.getData());
        return result;
    }

    @Anonymous
    @PostMapping("/detail")
    @Operation(
            summary = "Queries public discovery content details",
            description = "Does not return user IDs, moderation reasons, reviewers, or reserved prompts")
    public AjaxResult detail(@Valid @RequestBody DiscoveryDetailRequest request) {
        return AjaxResult.success(discoveryMediaBusinessService.getPublic(request.getId()));
    }
}
