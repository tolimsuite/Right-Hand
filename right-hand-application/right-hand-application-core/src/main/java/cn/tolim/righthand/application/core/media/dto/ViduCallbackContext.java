package cn.tolim.righthand.application.core.media.dto;

import java.util.Map;
import java.util.TreeMap;
import lombok.Data;

@Data
public class ViduCallbackContext {

    private final Map<String, String> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

    public void putHeader(String name, String value) {
        if (name != null) {
            headers.put(name, value);
        }
    }

    public String getHeader(String name) {
        return name == null ? null : headers.get(name);
    }
}
