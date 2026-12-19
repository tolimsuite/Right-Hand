package cn.tolim.righthand.communal.moderation;

import lombok.Data;

@Data
public class ModerationResult {
    private String suggestion;

    private String label;

    private String subLabel;

    private Integer score;

    private String requestId;

    private String fileMd5;

    private String rawJson;

    private boolean error;

    private String errorMessage;

    private String errorCode;

    public static ModerationResult error(String msg) {
        ModerationResult result = new ModerationResult();
        result.setError(true);
        result.setErrorMessage(msg);
        return result;
    }

    public static ModerationResult error(String code, String msg) {
        ModerationResult result = new ModerationResult();
        result.setError(true);
        result.setErrorCode(code);
        result.setErrorMessage(msg);
        return result;
    }
}
