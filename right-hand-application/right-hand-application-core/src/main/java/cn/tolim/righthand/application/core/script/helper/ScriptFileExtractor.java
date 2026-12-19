package cn.tolim.righthand.application.core.script.helper;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.support.exception.ServiceException;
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
            log.error("剧本文件解析失败：不支持的扩展名, ext={}", ext);
            throw new ServiceException("格式不支持");
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("剧本文件解析失败, fileName={}", file.getOriginalFilename(), e);
            throw new ServiceException("解析失败");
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
                log.error("剧本文件校验失败：命中二进制魔数, fileName={}", fileName);
                throw new ServiceException("内容非文本");
            }
        }
        int sniffLength = Math.min(bytes.length, BINARY_SNIFF_LENGTH);
        for (int i = 0; i < sniffLength; i++) {
            if (bytes[i] == 0) {
                log.error("剧本文件校验失败：内容含NUL字节, fileName={}", fileName);
                throw new ServiceException("内容非文本");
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
