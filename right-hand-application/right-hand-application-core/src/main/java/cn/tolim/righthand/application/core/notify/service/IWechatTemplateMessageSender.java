package cn.tolim.righthand.application.core.notify.service;

import cn.tolim.righthand.application.core.notify.vo.WechatTemplatePayload;
import cn.tolim.righthand.application.core.notify.vo.WechatTemplateSendResult;

public interface IWechatTemplateMessageSender {
    WechatTemplateSendResult send(WechatTemplatePayload payload);
}
