package com.righthand.sandbox.tencent;

public record TencentAgsCredentials(String secretId, String secretKey, String sessionToken) {
    @Override
    public String toString() {
        return "TencentAgsCredentials[redacted]";
    }
}
