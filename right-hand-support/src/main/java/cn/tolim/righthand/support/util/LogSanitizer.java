package cn.tolim.righthand.support.util;

public final class LogSanitizer {
    private LogSanitizer() {}

    public static String maskCode(String code) {
        if (code == null || code.isEmpty()) {
            return code;
        }
        int len = code.length();
        if (len == 1) {
            return "*";
        }
        return repeat('*', len - 1) + code.charAt(len - 1);
    }

    public static String maskPhone(String phone) {
        if (phone == null || phone.length() < 7) {
            return phone;
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    public static String maskEmail(String email) {
        if (email == null) {
            return null;
        }
        int at = email.indexOf('@');
        if (at <= 1) {
            return email;
        }
        return email.charAt(0) + repeat('*', at - 1) + email.substring(at);
    }

    public static String maskIdCard(String idCard) {
        if (idCard == null || idCard.length() < 7) {
            return idCard;
        }
        int len = idCard.length();
        return idCard.substring(0, 3) + repeat('*', len - 7) + idCard.substring(len - 4);
    }

    public static String maskName(String name) {
        if (name == null || name.isEmpty()) {
            return name;
        }
        if (name.length() == 1) {
            return "*";
        }
        return name.charAt(0) + repeat('*', name.length() - 1);
    }

    public static String maskSecret(String secret) {
        if (secret == null) {
            return null;
        }
        int len = secret.length();
        if (len <= 8) {
            return repeat('*', len);
        }
        return secret.substring(0, 4) + repeat('*', len - 8) + secret.substring(len - 4);
    }

    public static String maskOpenId(String openId) {
        if (openId == null || openId.length() < 7) {
            return openId;
        }
        return repeat('*', openId.length() - 6) + openId.substring(openId.length() - 6);
    }

    public static String maskUrl(String url) {
        if (url == null || url.indexOf('?') < 0) {
            return url;
        }
        String head = url.substring(0, url.indexOf('?') + 1);
        String query = url.substring(url.indexOf('?') + 1);
        StringBuilder sb = new StringBuilder(head);
        String[] pairs = query.split("&");
        for (int i = 0; i < pairs.length; i++) {
            String p = pairs[i];
            int eq = p.indexOf('=');
            if (eq > 0) {
                String k = p.substring(0, eq).toLowerCase();
                if (k.contains("signature")
                        || k.contains("sign")
                        || k.contains("token")
                        || k.contains("secret")
                        || k.contains("apikey")
                        || k.contains("api_key")
                        || k.contains("accesskey")) {
                    sb.append(p, 0, eq + 1).append("***");
                } else {
                    sb.append(p);
                }
            } else {
                sb.append(p);
            }
            if (i < pairs.length - 1) {
                sb.append('&');
            }
        }
        return sb.toString();
    }

    private static String repeat(char ch, int n) {
        if (n <= 0) {
            return "";
        }
        char[] arr = new char[n];
        java.util.Arrays.fill(arr, ch);
        return new String(arr);
    }
}
