package cn.tolim.righthand.application.core.compose.util;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.tolim.righthand.application.core.voice.util.DialogueSubtitleFormatter;

public final class SubtitleDialogueFingerprint {

    private static final String PREFIX = "DIALOGUE:";

    private SubtitleDialogueFingerprint() {}

    public static String of(String dialogue) {
        String formatted = DialogueSubtitleFormatter.format(dialogue);
        return StrUtil.isBlank(formatted) ? null : DigestUtil.sha256Hex(PREFIX + formatted);
    }
}
