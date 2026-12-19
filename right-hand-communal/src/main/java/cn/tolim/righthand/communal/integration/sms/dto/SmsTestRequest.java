package cn.tolim.righthand.communal.integration.sms.dto;

import lombok.Data;

@Data
public class SmsTestRequest {

    private String phone;

    private String code;
}
