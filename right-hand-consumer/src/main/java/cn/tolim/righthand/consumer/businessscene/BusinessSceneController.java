package cn.tolim.righthand.consumer.businessscene;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.businessscene.BusinessEntrypointService;
import cn.tolim.righthand.application.core.businessscene.BusinessSceneQuoteService;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.result.AjaxResult;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(API_PATH + "/user/business-scene")
public class BusinessSceneController {
    private final BusinessEntrypointService scenes;
    private final BusinessSceneQuoteService quotes;

    public BusinessSceneController(BusinessEntrypointService scenes, BusinessSceneQuoteService quotes) {
        this.scenes = scenes;
        this.quotes = quotes;
    }

    @GetMapping("/{scene}/catalog")
    public AjaxResult catalog(@PathVariable("scene") String scene) {
        SecurityUtils.getUserId();
        return AjaxResult.success(scenes.read(scene));
    }

    @PostMapping("/{scene}/quote")
    public AjaxResult quote(@PathVariable("scene") String scene, @RequestBody BusinessSceneQuoteService.Request input) {
        return AjaxResult.success(quotes.quote(scene, input, SecurityUtils.getUserId()));
    }
}
