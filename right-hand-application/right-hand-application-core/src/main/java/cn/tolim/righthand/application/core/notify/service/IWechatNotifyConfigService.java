package cn.tolim.righthand.application.core.notify.service;

import cn.tolim.righthand.application.core.notify.config.WechatNotifyConfig;
import cn.tolim.righthand.application.core.notify.vo.WechatNotifyPublicVO;
import cn.tolim.righthand.application.core.notify.vo.WechatNotifyStatusVO;
import java.util.List;

public interface IWechatNotifyConfigService {
    String CATEGORY = "wx_notify";

    String CONFIG_NAME = "templateConfig";

    WechatNotifyConfig getConfig();

    WechatNotifyConfig saveConfig(WechatNotifyConfig config);

    WechatNotifyStatusVO getStatus();

    WechatNotifyPublicVO getPublicStatus();

    List<String> getRules();
}
