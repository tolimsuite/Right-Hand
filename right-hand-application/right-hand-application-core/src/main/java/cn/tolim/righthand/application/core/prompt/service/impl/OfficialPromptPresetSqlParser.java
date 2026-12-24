package cn.tolim.righthand.application.core.prompt.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandPromptLib;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import org.springframework.core.io.ClassPathResource;

final class OfficialPromptPresetSqlParser {
    static final String RESOURCE_PATH = "promptlib/official-right-hand-prompt-lib.sql";
    static final String PRESET_MARKER_PREFIX = "right-hand-init.sql#";
    /** Previously imported rows keep this marker until the next idempotent import migrates them. */
    static final String LEGACY_PRESET_MARKER_PREFIX = "aid-init.sql#";

    private static final String INSERT_PREFIX = "INSERT INTO `right_hand_prompt_lib` VALUES (";
    private static final String LEGACY_INSERT_PREFIX = "INSERT INTO `aid_prompt_lib` VALUES (";
    private static final int FIELD_COUNT = 16;
    private static final DateTimeFormatter SOURCE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    List<RightHandPromptLib> parseResource() {
        ClassPathResource resource = new ClassPathResource(RESOURCE_PATH);
        try (InputStream input = resource.getInputStream();
                Reader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            return parse(reader);
        } catch (IOException exception) {
            throw new ServiceException(Messages.get(
                    "error.application_core.prompt.service.impl.official_prompt_preset_import_service.1",
                    RESOURCE_PATH));
        }
    }

    List<RightHandPromptLib> parse(Reader reader) {
        List<RightHandPromptLib> presets = new ArrayList<>();
        try (BufferedReader buffered = new BufferedReader(reader)) {
            String line;
            int lineNumber = 0;
            while ((line = buffered.readLine()) != null) {
                lineNumber++;
                if (StrUtil.isBlank(line)) {
                    continue;
                }
                try {
                    presets.add(toPreset(parseValues(line)));
                } catch (RuntimeException exception) {
                    throw new ServiceException(Messages.get(
                            "error.application_core.prompt.service.impl.official_prompt_preset_import_service.2",
                            lineNumber));
                }
            }
        } catch (IOException exception) {
            throw new ServiceException(Messages.get(
                    "error.application_core.prompt.service.impl.official_prompt_preset_import_service.1",
                    RESOURCE_PATH));
        }
        if (presets.isEmpty()) {
            throw new ServiceException(Messages.get(
                    "error.application_core.prompt.service.impl.official_prompt_preset_import_service.2", 0));
        }
        return presets;
    }

    private static List<String> parseValues(String line) {
        String prefix = line.startsWith(INSERT_PREFIX)
                ? INSERT_PREFIX
                : line.startsWith(LEGACY_INSERT_PREFIX) ? LEGACY_INSERT_PREFIX : null;
        if (prefix == null || !line.endsWith(");")) {
            throw new IllegalArgumentException("not a right_hand_prompt_lib insert statement");
        }
        String body = line.substring(prefix.length(), line.length() - 2);
        List<String> values = new ArrayList<>();
        int index = 0;
        while (index < body.length()) {
            index = skipWhitespace(body, index);
            if (index < body.length() && body.charAt(index) == '\'') {
                int[] next = new int[1];
                values.add(readQuoted(body, index, next));
                index = next[0];
            } else {
                int start = index;
                while (index < body.length() && body.charAt(index) != ',') {
                    index++;
                }
                String token = body.substring(start, index).trim();
                values.add("NULL".equalsIgnoreCase(token) ? null : token);
            }
            index = skipWhitespace(body, index);
            if (index < body.length()) {
                if (body.charAt(index) != ',') {
                    throw new IllegalArgumentException("missing comma between values");
                }
                index++;
                index = skipWhitespace(body, index);
            }
        }
        if (values.size() != FIELD_COUNT) {
            throw new IllegalArgumentException("expected 16 columns but found " + values.size());
        }
        return values;
    }

    private static String readQuoted(String body, int start, int[] next) {
        StringBuilder text = new StringBuilder();
        int index = start + 1;
        while (index < body.length()) {
            char current = body.charAt(index++);
            if (current == '\\' && index < body.length()) {
                char escaped = body.charAt(index++);
                switch (escaped) {
                    case 'n' -> text.append('\n');
                    case 'r' -> text.append('\r');
                    case 't' -> text.append('\t');
                    default -> text.append(escaped);
                }
            } else if (current == '\'') {
                if (index < body.length() && body.charAt(index) == '\'') {
                    text.append('\'');
                    index++;
                } else {
                    next[0] = index;
                    return text.toString();
                }
            } else {
                text.append(current);
            }
        }
        throw new IllegalArgumentException("unterminated quoted value");
    }

    private static int skipWhitespace(String text, int index) {
        while (index < text.length() && Character.isWhitespace(text.charAt(index))) {
            index++;
        }
        return index;
    }

    private static RightHandPromptLib toPreset(List<String> values) {
        if (!"0".equals(values.get(1))) {
            throw new IllegalArgumentException("official preset must have user_id=0");
        }
        RightHandPromptLib preset = new RightHandPromptLib();
        preset.setId(Long.valueOf(values.get(0)));
        preset.setUserId(0L);
        preset.setPromptType(values.get(2));
        preset.setPromptName(values.get(3));
        preset.setPromptContent(values.get(4));
        preset.setPromptContentEn(values.get(5));
        preset.setVersion(parseInteger(values.get(6)));
        preset.setCoverUrl(adaptCoverUrl(values.get(7)));
        preset.setSortOrder(parseLong(values.get(8)));
        preset.setStatus(values.get(9));
        preset.setDelFlag(values.get(10));
        preset.setCreateTime(parseTime(values.get(11)));
        preset.setCreateBy(PRESET_MARKER_PREFIX + values.get(0));
        preset.setUpdateTime(parseTime(values.get(13)));
        preset.setUpdateBy(values.get(14));
        preset.setRemark(values.get(15));
        return preset;
    }

    private static String adaptCoverUrl(String sourceUrl) {
        if (StrUtil.isBlank(sourceUrl)) {
            return null;
        }
        String adapted = sourceUrl.startsWith("/aid/") ? "/profile" + sourceUrl : sourceUrl;
        return adapted.replace(" ", "%20");
    }

    private static Integer parseInteger(String value) {
        return value == null ? null : Integer.valueOf(value);
    }

    private static Long parseLong(String value) {
        return value == null ? null : Long.valueOf(value);
    }

    private static Timestamp parseTime(String value) {
        return value == null ? null : Timestamp.valueOf(LocalDateTime.parse(value, SOURCE_TIME));
    }
}
