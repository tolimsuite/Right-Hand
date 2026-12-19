package cn.tolim.righthand.communal.integration.sms.entity;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class SmsResult {

    private boolean isSuccess;

    private String message;

    private String response;
}
