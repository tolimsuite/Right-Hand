package cn.tolim.righthand.application.core.script.helper;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.nio.charset.StandardCharsets;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
public final class ScriptFileExtractor {
    public static final String EXT_TXT = "txt";

    private static final char UTF8_BOM = '\uFEFF';

    private static final int BINARY_SNIFF_LENGTH = 8192;

    private static final byte[][] BINARY_MAGIC_HEADERS = {
        {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF},
        {(byte) 0x89, 'P', 'N', 'G'},
        {'G', 'I', 'F', '8', '7', 'a'},
        {'G', 'I', 'F', '8', '9', 'a'},
        {'P', 'K', 0x03, 0x04},
        {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1},
        {'%', 'P', 'D', 'F', '-'},
    };

    private ScriptFileExtractor() {}

    public static String extractText(MultipartFile file, String ext) {
        try {
            if (EXT_TXT.equals(ext)) {
                return extractTxt(file);
            }
            log.error(Messages.get("log.application_core.script.helper.script_file_extractor.1", ext));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.4"));
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.script.helper.script_file_extractor.2", file.getOriginalFilename()),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.49"));
        }
    }

    private static String extractTxt(MultipartFile file) throws Exception {
        byte[] bytes = file.getBytes();
        assertNotBinary(bytes, file.getOriginalFilename());
        String text = new String(bytes, StandardCharsets.UTF_8);
        if (StrUtil.isNotEmpty(text) && text.charAt(0) == UTF8_BOM) {
            text = text.substring(1);
        }
        return text;
    }

    private static void assertNotBinary(byte[] bytes, String fileName) {
        if (bytes == null || bytes.length == 0) {
            return;
        }
        for (byte[] magic : BINARY_MAGIC_HEADERS) {
            if (startsWith(bytes, magic)) {
                log.error(Messages.get("log.application_core.script.helper.script_file_extractor.3", fileName));
                throw new ServiceException(
                        Messages.get("error.application_core.script.helper.script_file_extractor.1"));
            }
        }
        int sniffLength = Math.min(bytes.length, BINARY_SNIFF_LENGTH);
        for (int i = 0; i < sniffLength; i++) {
            if (bytes[i] == 0) {
                log.error(Messages.get("log.application_core.script.helper.script_file_extractor.4", fileName));
                throw new ServiceException(
                        Messages.get("error.application_core.script.helper.script_file_extractor.1"));
            }
        }
    }

    private static boolean startsWith(byte[] bytes, byte[] prefix) {
        if (bytes.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (bytes[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }
}
