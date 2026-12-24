package cn.tolim.righthand.application.core.asset.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.enums.StyleCategoryEnum;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.core.io.ClassPathResource;

final class OfficialComicAssetSourceParser {
    static final String RESOURCE_PATH = "asset/official-right-hand-comic-asset.json";
    static final String IMPORT_MARKER_PREFIX = "right-hand-init.sql#";
    /** Previously imported rows keep this marker until the next idempotent import migrates them. */
    static final String LEGACY_IMPORT_MARKER_PREFIX = "aid-init.sql#";

    private static final String STYLE_ASSET_TYPE = "style";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final DateTimeFormatter SOURCE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    List<OfficialComicAssetPreset> parseResource() {
        ClassPathResource resource = new ClassPathResource(RESOURCE_PATH);
        try (InputStream input = resource.getInputStream()) {
            return parse(input);
        } catch (IOException exception) {
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.service.impl.official_comic_asset_import_service.1", RESOURCE_PATH));
        }
    }

    List<OfficialComicAssetPreset> parse(InputStream input) {
        try {
            JsonNode root = JSON.readTree(input);
            if (root == null || !root.isObject() || !root.path("assets").isArray()) {
                throw malformed("assets");
            }
            List<OfficialComicAssetPreset> presets = new ArrayList<>();
            Set<Long> sourceIds = new HashSet<>();
            Set<String> naturalKeys = new HashSet<>();
            for (JsonNode node : root.path("assets")) {
                OfficialComicAssetPreset preset = toPreset(node);
                if (!sourceIds.add(preset.sourceId())) {
                    throw new ServiceException(Messages.get(
                            "error.application_core.asset.service.impl.official_comic_asset_import_service.5",
                            "sourceId=" + preset.sourceId()));
                }
                String naturalKey = preset.assetType() + "/" + preset.assetName();
                if (!naturalKeys.add(naturalKey)) {
                    throw new ServiceException(Messages.get(
                            "error.application_core.asset.service.impl.official_comic_asset_import_service.5",
                            naturalKey));
                }
                presets.add(preset);
            }
            if (presets.isEmpty()) {
                throw malformed("assets is empty");
            }
            int styleCount = (int) presets.stream()
                    .filter(preset -> STYLE_ASSET_TYPE.equals(preset.assetType()))
                    .count();
            int categoryRelations = presets.stream()
                    .mapToInt(preset -> preset.categoryCodes().size())
                    .sum();
            if (root.path("sourceAssetCount").asInt(-1) != presets.size()
                    || root.path("styleCount").asInt(-1) != styleCount
                    || root.path("styleCategoryRelationCount").asInt(-1) != categoryRelations) {
                throw malformed("summary counts");
            }
            return List.copyOf(presets);
        } catch (IOException exception) {
            throw malformed("unreadable JSON");
        }
    }

    private static OfficialComicAssetPreset toPreset(JsonNode node) {
        long sourceId = requiredLong(node, "sourceId");
        String assetType = requiredText(node, "assetType");
        String assetName = requiredText(node, "assetName");
        String imageUrl = adaptImageUrl(requiredText(node, "imageUrl"));
        String promptText = requiredText(node, "promptText");
        String delFlag = requiredText(node, "delFlag");
        String updateBy = optionalText(node, "updateBy");
        return new OfficialComicAssetPreset(
                sourceId,
                assetType,
                assetName,
                optionalText(node, "personalityDesc"),
                promptText,
                imageUrl,
                delFlag,
                parseTime(node, "createTime"),
                updateBy,
                parseTime(node, "updateTime"),
                optionalText(node, "remark"),
                parseCategoryCodes(node, assetType, assetName));
    }

    private static List<String> parseCategoryCodes(JsonNode node, String assetType, String assetName) {
        JsonNode codes = node.get("categoryCodes");
        if (codes == null || codes.isNull()) {
            if (STYLE_ASSET_TYPE.equals(assetType)) {
                throw new ServiceException(Messages.get(
                        "error.application_core.asset.service.impl.official_comic_asset_import_service.3", assetName));
            }
            return List.of();
        }
        if (!codes.isArray()) {
            throw malformed("categoryCodes");
        }
        EnumSet<StyleCategoryEnum> categories = EnumSet.noneOf(StyleCategoryEnum.class);
        for (JsonNode codeNode : codes) {
            String code = codeNode.isTextual() ? codeNode.asText().trim() : "";
            StyleCategoryEnum category = StyleCategoryEnum.fromCode(code);
            if (category == null) {
                throw new ServiceException(Messages.get(
                        "error.application_core.asset.service.impl.official_comic_asset_import_service.4",
                        code,
                        assetName));
            }
            categories.add(category);
        }
        if (STYLE_ASSET_TYPE.equals(assetType) && categories.isEmpty()) {
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.service.impl.official_comic_asset_import_service.3", assetName));
        }
        if (!STYLE_ASSET_TYPE.equals(assetType)) {
            return List.of();
        }
        return categories.stream()
                .sorted(Comparator.comparingInt(StyleCategoryEnum::getSortOrder))
                .map(StyleCategoryEnum::getCode)
                .toList();
    }

    private static String adaptImageUrl(String sourceUrl) {
        String trimmed = sourceUrl.trim();
        String adapted = trimmed.startsWith("/aid/") ? "/profile" + trimmed : trimmed;
        return adapted.replace(" ", "%20");
    }

    private static long requiredLong(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isIntegralNumber() || value.asLong() <= 0) {
            throw malformed(field);
        }
        return value.asLong();
    }

    private static String requiredText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isTextual() || StrUtil.isBlank(value.asText())) {
            throw malformed(field);
        }
        return value.asText();
    }

    private static String optionalText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isTextual()) {
            throw malformed(field);
        }
        return value.asText();
    }

    private static Timestamp parseTime(JsonNode node, String field) {
        String value = optionalText(node, field);
        if (StrUtil.isBlank(value)) {
            return null;
        }
        try {
            return Timestamp.valueOf(LocalDateTime.parse(value, SOURCE_TIME));
        } catch (DateTimeParseException exception) {
            throw malformed(field);
        }
    }

    private static ServiceException malformed(String detail) {
        return new ServiceException(Messages.get(
                "error.application_core.asset.service.impl.official_comic_asset_import_service.2", detail));
    }
}
