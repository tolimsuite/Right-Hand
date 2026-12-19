package cn.tolim.righthand.communal.integration.wxlogin.utils;

import cn.tolim.righthand.communal.integration.wxlogin.core.WxLoginTemplateFactory;
import cn.tolim.righthand.communal.utils.spring.SpringUtils;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.chanjar.weixin.mp.api.WxMpService;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class WxLoginUtils {

    public static WxMpService getWxMpService() {
        return SpringUtils.getBean(WxLoginTemplateFactory.class).getWxMpService();
    }

    public static boolean isEnabled() {
        return SpringUtils.getBean(WxLoginTemplateFactory.class).isEnabled();
    }

    public static void refresh() {
        SpringUtils.getBean(WxLoginTemplateFactory.class).refresh();
    }
}
