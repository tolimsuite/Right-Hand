package cn.tolim.righthand.application.core.providerbalance.model;

import lombok.Data;

@Data
public class ProviderBalanceSettings {
    private boolean enabled;
    private boolean dailyReportEnabled;
    private String dailyReportTime = "09:00";
    private int defaultRepeatIntervalMinutes = 360;
    private int failureRetryMinutes = 10;
    private int snapshotRetentionDays = 90;
    private int deliveryRetentionDays = 180;
    private String smsTemplateId;
}
