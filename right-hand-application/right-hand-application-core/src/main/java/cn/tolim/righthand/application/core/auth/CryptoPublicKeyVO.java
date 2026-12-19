package cn.tolim.righthand.application.core.auth;

import lombok.Data;

@Data
public class CryptoPublicKeyVO {

    private String publicKey;

    private String algorithm = "RSA-OAEP-SHA256";

    private Long serverTime;

    public CryptoPublicKeyVO(String publicKey, Long serverTime) {
        this.publicKey = publicKey;
        this.serverTime = serverTime;
    }
}
