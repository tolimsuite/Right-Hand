package cn.tolim.righthand.communal.integration.wxlogin.core;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.integration.wxlogin.config.WxLoginConfigManager;
import cn.tolim.righthand.communal.integration.wxlogin.properties.WxLoginProperties;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import me.chanjar.weixin.mp.api.WxMpService;
import me.chanjar.weixin.mp.api.impl.WxMpServiceImpl;
import me.chanjar.weixin.mp.bean.message.WxMpXmlOutMessage;
import me.chanjar.weixin.mp.bean.message.WxMpXmlOutTextMessage;
import me.chanjar.weixin.mp.config.impl.WxMpDefaultConfigImpl;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class WxLoginTemplateFactory {

    private final WxLoginConfigManager wxLoginConfigManager;

    private volatile WxMpService wxMpService;

    public WxMpService getWxMpService() {
        if (!wxLoginConfigManager.isEnabled()) {
            throw new WxLoginException("微信公众号登录服务未启用");
        }
        return getOrCreateWxMpService();
    }

    public WxMpService getWxMpServiceWithoutCheck() {
        return getOrCreateWxMpService();
    }

    private WxMpService getOrCreateWxMpService() {
        if (wxMpService == null) {
            synchronized (this) {
                if (wxMpService == null) {
                    wxMpService = createWxMpService();
                }
            }
        }
        return wxMpService;
    }

    private WxMpService createWxMpService() {
        WxLoginProperties properties = wxLoginConfigManager.getWxLoginProperties();

        WxMpService service = new WxMpServiceImpl();
        WxMpDefaultConfigImpl config = new WxMpDefaultConfigImpl();
        config.setAppId(properties.getAppId());
        config.setSecret(properties.getSecret());
        config.setToken(properties.getToken());
        config.setAesKey(properties.getEncodingAesKey());
        service.setWxMpConfigStorage(config);

        log.info("创建 WxMpService 实例: appId={}", maskAppId(properties.getAppId()));
        return service;
    }

    public void refresh() {
        wxLoginConfigManager.refresh();

        synchronized (this) {
            wxMpService = null;
        }

        log.info("微信公众号登录配置已刷新");
    }

    public String buildSubscribeReplyXml(String userOpenId, String mpAccount, boolean encrypted) {
        String content = wxLoginConfigManager.getSubscribeReplyContent();
        if (StrUtil.isBlank(content) || StrUtil.hasBlank(userOpenId, mpAccount)) {
            return null;
        }
        try {
            WxMpXmlOutTextMessage outMessage = WxMpXmlOutMessage.TEXT()
                    .content(content)
                    .toUser(userOpenId)
                    .fromUser(mpAccount)
                    .build();
            return encrypted
                    ? outMessage.toEncryptedXml(getOrCreateWxMpService().getWxMpConfigStorage())
                    : outMessage.toXml();
        } catch (Exception e) {
            log.error("构建关注回复消息失败", e);
            return null;
        }
    }

    public Map<String, String> getCurrentConfig() {
        return wxLoginConfigManager.getCurrentConfig();
    }

    public boolean isEnabled() {
        return wxLoginConfigManager.isEnabled();
    }

    private String maskAppId(String appId) {
        if (appId == null || appId.length() <= 8) {
            return appId;
        }
        return appId.substring(0, 4) + "****" + appId.substring(appId.length() - 4);
    }
}
