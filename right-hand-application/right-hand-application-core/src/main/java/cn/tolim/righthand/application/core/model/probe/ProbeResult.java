package cn.tolim.righthand.application.core.model.probe;

import lombok.Data;

@Data
public class ProbeResult {

    private boolean ok;

    private String message;

    private String detail;

    public static ProbeResult ok(String message) {
        ProbeResult result = new ProbeResult();
        result.setOk(true);
        result.setMessage(message);
        return result;
    }

    public static ProbeResult fail(String message, String detail) {
        ProbeResult result = new ProbeResult();
        result.setOk(false);
        result.setMessage(message);
        result.setDetail(detail);
        return result;
    }
}
