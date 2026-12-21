package cn.tolim.righthand.consumer.rps;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.rps.voice.dto.RoleVoiceBindRequest;
import cn.tolim.righthand.application.core.rps.voice.dto.RoleVoiceQueryRequest;
import cn.tolim.righthand.application.core.rps.voice.dto.RoleVoiceUnbindRequest;
import cn.tolim.righthand.application.core.rps.voice.service.IRoleVoiceBindingBusinessService;
import cn.tolim.righthand.application.core.rps.voice.vo.RoleVoiceBindingVO;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import java.util.HashSet;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/user/asset/rps/voice")
public class RoleVoiceBindingController extends BaseController {
    private static final Set<String> SAFE_SHORT_MESSAGES = buildSafeShortMessages();

    private static Set<String> buildSafeShortMessages() {
        Set<String> s = new HashSet<>();
        s.add("角色不存在");
        s.add("角色不能空");
        s.add("不是角色");
        s.add("音色不存在");
        s.add("音色不能空");
        s.add("音色已下架");
        s.add("音频不存在");
        s.add("请选择一种音色");
        s.add("语速越界");
        s.add("音调越界");
        s.add("情感不支持");
        s.add("音色不支持情感");
        s.add("绑定失败");
        s.add("解绑失败");
        s.add("查询失败");
        return s;
    }

    @Resource
    private IRoleVoiceBindingBusinessService roleVoiceBindingBusinessService;

    @PostMapping("/bind")
    public AjaxResult bind(@Valid @RequestBody RoleVoiceBindRequest request) {
        try {
            Long userId = SecurityUtils.getUserId();
            RoleVoiceBindingVO vo = roleVoiceBindingBusinessService.bindVoice(request, userId);
            return success(vo);
        } catch (Exception e) {
            return error(
                    normalize(
                            e,
                            Messages.get(
                                    "error.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.1")));
        }
    }

    @PostMapping("/unbind")
    public AjaxResult unbind(@Valid @RequestBody RoleVoiceUnbindRequest request) {
        try {
            Long userId = SecurityUtils.getUserId();
            roleVoiceBindingBusinessService.unbindVoice(request.getAssetId(), userId);
            return success(Messages.get("message.consumer.rps.role_voice_binding_controller.1"));
        } catch (Exception e) {
            return error(
                    normalize(
                            e,
                            Messages.get(
                                    "error.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.3")));
        }
    }

    @PostMapping("/query")
    public AjaxResult query(@Valid @RequestBody RoleVoiceQueryRequest request) {
        try {
            Long userId = SecurityUtils.getUserId();
            RoleVoiceBindingVO vo = roleVoiceBindingBusinessService.queryByAssetId(request.getAssetId(), userId);
            return success(vo);
        } catch (Exception e) {
            return error(
                    normalize(
                            e,
                            Messages.get(
                                    "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.9")));
        }
    }

    private String normalize(Exception e, String fallback) {
        String msg = e.getMessage();
        if (StrUtil.isNotBlank(msg) && SAFE_SHORT_MESSAGES.contains(msg)) {
            return msg;
        }
        log.error(Messages.get("log.consumer.rps.role_voice_binding_controller.1", fallback, msg), e);
        return fallback;
    }
}
