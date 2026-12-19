package cn.tolim.righthand.application.core.script.helper;

import cn.hutool.crypto.digest.DigestUtil;

public final class UserScriptContentHash {
    private UserScriptContentHash() {}

    public static String calculate(String content) {
        return DigestUtil.sha256Hex(content == null ? "" : content);
    }
}
