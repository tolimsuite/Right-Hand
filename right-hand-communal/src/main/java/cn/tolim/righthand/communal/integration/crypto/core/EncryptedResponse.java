package cn.tolim.righthand.communal.integration.crypto.core;

import lombok.Data;

@Data
public class EncryptedResponse {

    private final boolean encrypted = true;

    private String iv;

    private boolean gzip;

    private String data;

    public EncryptedResponse(String iv, boolean gzip, String data) {
        this.iv = iv;
        this.gzip = gzip;
        this.data = data;
    }
}
