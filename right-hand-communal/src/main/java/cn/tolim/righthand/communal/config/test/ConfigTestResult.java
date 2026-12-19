package cn.tolim.righthand.communal.config.test;

import lombok.Data;

@Data
public class ConfigTestResult {

    private boolean success;

    private String message;

    private String details;

    private String outputText;

    private String mediaStatus;

    private String mediaType;

    private String mediaUrl;

    private String confirmationToken;

    private String testRunId;

    private String testSpec;

    private java.math.BigDecimal estimatedCredits;

    private long elapsedMs;

    private String provider;

    public static ConfigTestResult ok(String message) {
        ConfigTestResult result = new ConfigTestResult();
        result.setSuccess(true);
        result.setMessage(message);
        return result;
    }

    public static ConfigTestResult ok(String message, String provider) {
        ConfigTestResult result = ok(message);
        result.setProvider(provider);
        return result;
    }

    public static ConfigTestResult fail(String message) {
        ConfigTestResult result = new ConfigTestResult();
        result.setSuccess(false);
        result.setMessage(message);
        return result;
    }
}
