package cn.tolim.righthand.consumer.user;

import cn.tolim.righthand.application.core.notify.service.IWechatNotifyService;
import cn.tolim.righthand.application.core.notify.vo.WechatNotifyPreferenceVO;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "微信通知偏好", description = "C端微信模板消息推送偏好设置接口")
@RestController
@RequestMapping("/api/user/wechat-notify")
public class WechatNotifyController extends BaseController {
    @Resource
    private IWechatNotifyService wechatNotifyService;

    @PostMapping("/preference")
    public AjaxResult preference() {
        Long userId = SecurityUtils.getUserId();
        WechatNotifyPreferenceVO vo = wechatNotifyService.getPreference(userId);
        return success(vo);
    }

    @PostMapping("/enable")
    public AjaxResult enable() {
        Long userId = SecurityUtils.getUserId();
        WechatNotifyPreferenceVO vo = wechatNotifyService.enable(userId);
        return success(vo);
    }

    @PostMapping("/disable")
    public AjaxResult disable() {
        Long userId = SecurityUtils.getUserId();
        WechatNotifyPreferenceVO vo = wechatNotifyService.disable(userId);
        return success(vo);
    }
}
