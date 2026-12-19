package cn.tolim.righthand.communal.utils;

import java.text.Normalizer;

public final class AssetNameNormalizer {
    public static final int MAX_DISPLAY_LENGTH = 100;

    public static final int MAX_NORMALIZED_LENGTH = 255;

    private AssetNameNormalizer() {}

    public static String normalize(String name) {
        if (name == null) {
            return "";
        }
        String compatibilityNormalized = Normalizer.normalize(name, Normalizer.Form.NFKC);
        StringBuilder result = new StringBuilder(compatibilityNormalized.length());
        boolean pendingSpace = false;
        for (int offset = 0; offset < compatibilityNormalized.length(); ) {
            int codePoint = compatibilityNormalized.codePointAt(offset);
            offset += Character.charCount(codePoint);
            if (Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint)) {
                pendingSpace = result.length() > 0;
                continue;
            }
            if (pendingSpace) {
                result.append(' ');
                pendingSpace = false;
            }
            if (codePoint >= 'A' && codePoint <= 'Z') {
                codePoint += 'a' - 'A';
            }
            result.appendCodePoint(codePoint);
        }
        return result.toString();
    }
}
