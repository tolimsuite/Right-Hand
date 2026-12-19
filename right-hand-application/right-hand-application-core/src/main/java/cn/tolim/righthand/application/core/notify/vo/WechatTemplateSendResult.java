package cn.tolim.righthand.application.core.notify.vo;

import lombok.Data;

@Data
public class WechatTemplateSendResult {
    private Integer errcode;

    private String errmsg;

    private Long msgid;

    private String rawResponse;

    public boolean success() {
        return Integer.valueOf(0).equals(errcode);
    }
}
