package cn.tolim.righthand.application.core.upgrade.dto;

import lombok.Data;

@Data
public class OfficialApiStatusVo {

    private String remoteBaseUrl;

    private String localBaseUrl;

    private String websiteUrl;

    private boolean changed;
}
