package cn.tolim.righthand.communal.integration.crypto.config;

import lombok.Data;

@Data
public class ApiCryptoConfig {

    private boolean enabled = false;

    private boolean gzipEnabled = true;

    private int gzipThreshold = 1024;

    private long maxPlainSize = 20L * 1024 * 1024;

    private long timestampWindowMs = 5L * 60 * 1000;

    private String publicKey;

    private String privateKey;
}
