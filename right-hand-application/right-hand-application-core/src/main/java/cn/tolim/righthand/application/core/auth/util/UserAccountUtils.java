package cn.tolim.righthand.application.core.auth.util;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.RandomUtil;
import java.security.SecureRandom;
import java.util.Base64;

public final class UserAccountUtils {

    public static final Long DEFAULT_ROLE_ID = 2L;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private UserAccountUtils() {}

    public static String generateUnusablePassword() {
        byte[] randomBytes = new byte[16];
        SECURE_RANDOM.nextBytes(randomBytes);
        return IdUtil.fastSimpleUUID() + "-"
                + Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
    }

    public static String generateUserName() {
        String timestamp = String.valueOf(System.currentTimeMillis());
        String timestampSuffix = timestamp.substring(timestamp.length() - 8);
        String randomSuffix = RandomUtil.randomString(4);
        return "u_" + timestampSuffix + "_" + randomSuffix;
    }

    public static String generateNickname() {
        return "RIGHT_HAND_" + RandomUtil.randomString(6);
    }
}
