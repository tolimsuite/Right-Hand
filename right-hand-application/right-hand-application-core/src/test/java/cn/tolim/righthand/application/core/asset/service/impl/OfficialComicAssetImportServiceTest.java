package cn.tolim.righthand.application.core.asset.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import cn.tolim.righthand.application.core.asset.vo.OfficialComicAssetImportResultVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicAsset;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicAssetCategory;
import cn.tolim.righthand.application.core.platform.mapper.RightHandComicAssetCategoryMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandComicAssetMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class OfficialComicAssetImportServiceTest {
    private final OfficialComicAssetSourceParser parser = new OfficialComicAssetSourceParser();

    @Test
    void parsesAll306UpstreamRowsWithAdaptedCoversAndStyleCategories() {
        List<OfficialComicAssetPreset> presets = parser.parseResource();

        assertEquals(306, presets.size());
        assertEquals(
                306,
                presets.stream()
                        .map(OfficialComicAssetPreset::sourceId)
                        .distinct()
                        .count());
        Map<String, Long> typeCounts = presets.stream()
                .collect(Collectors.groupingBy(OfficialComicAssetPreset::assetType, Collectors.counting()));
        assertEquals(51L, typeCounts.get("style"));
        assertEquals(45L, typeCounts.get("reference_scene"));
        assertEquals(60L, typeCounts.get("reference_character"));
        assertEquals(30L, typeCounts.get("reference_prop"));
        assertEquals(30L, typeCounts.get("pose"));
        assertEquals(30L, typeCounts.get("effect"));
        assertEquals(30L, typeCounts.get("expression"));
        assertEquals(30L, typeCounts.get("sketch"));
        assertTrue(presets.stream().allMatch(preset -> preset.imageUrl().startsWith("/profile/aid/")));
        assertEquals(
                105,
                presets.stream()
                        .mapToInt(preset -> preset.categoryCodes().size())
                        .sum());
        assertTrue(presets.stream()
                .filter(preset -> "style".equals(preset.assetType()))
                .allMatch(preset -> !preset.categoryCodes().isEmpty()));
        assertTrue(presets.stream()
                .filter(preset -> !"style".equals(preset.assetType()))
                .allMatch(preset -> preset.categoryCodes().isEmpty()));

        OfficialComicAssetPreset first = presets.get(0);
        assertEquals(1L, first.sourceId());
        assertEquals("style", first.assetType());
        assertEquals("赛博朋克风", first.assetName());
        assertEquals("赛博朋克数字概念插画风格，突出冷峻的未来都市美术设定，2D数字绘画，厚涂笔触，霓虹品红与青蓝为主调，低饱和冷调，冷峻压抑的未来感。", first.promptText());
        assertEquals("/profile/aid/style/sample/1-linghu_01.jpg", first.imageUrl());
        assertEquals(List.of("two_d", "japanese"), first.categoryCodes());
        assertEquals("0", first.delFlag());
        assertEquals(1774887617000L, first.createTime().getTime());

        OfficialComicAssetPreset reference = presets.stream()
                .filter(preset -> preset.sourceId() == 52L)
                .findFirst()
                .orElseThrow();
        assertEquals("reference_scene", reference.assetType());
        assertEquals("现代居家客厅·日·内景·春·晴·无人", reference.assetName());
        assertTrue(reference.personalityDesc().startsWith("cinematic wide shot"));
        assertTrue(reference.promptText().startsWith("现代温馨客厅"));
        assertEquals("/profile/aid/lib/scene/2026/07/09/现代居家客厅·日·内景·春·晴·无人.png", reference.imageUrl());
        assertTrue(reference.categoryCodes().isEmpty());

        OfficialComicAssetPreset last = presets.get(305);
        assertEquals(306L, last.sourceId());
        assertEquals("reference_character", last.assetType());
        assertTrue(last.imageUrl().startsWith("/profile/aid/lib/character/2026/07/10/"));
    }

    @Test
    void adaptsSpacesInSourcePathsAndRejectsUnknownStyleCategories() {
        String spaced = minimalSource("/aid/style/sample/a b.jpg", "two_d");
        List<OfficialComicAssetPreset> adapted =
                parser.parse(new ByteArrayInputStream(spaced.getBytes(StandardCharsets.UTF_8)));
        assertEquals("/profile/aid/style/sample/a%20b.jpg", adapted.get(0).imageUrl());

        String unknown = minimalSource("/aid/style/sample/a.jpg", "not_a_category");
        ServiceException failure = assertThrows(
                ServiceException.class,
                () -> parser.parse(new ByteArrayInputStream(unknown.getBytes(StandardCharsets.UTF_8))));
        assertTrue(failure.getMessage().contains("not_a_category"));
    }

    @Test
    void importsAll306OnceThenIsIdempotentOnRepeat() {
        Store store = new Store();
        OfficialComicAssetImportService service = store.service();

        OfficialComicAssetImportResultVO first = service.importOfficialAssets();

        assertEquals(new OfficialComicAssetImportResultVO(306, 306, 0, 0, 51, 105, 105), first);
        assertEquals(306, store.assets.size());
        assertEquals(105, store.categories.size());
        assertTrue(store.assets.values().stream()
                .allMatch(asset -> asset.getCreateBy().startsWith("right-hand-init.sql#")));
        assertEquals(
                51,
                store.categories.stream()
                        .map(RightHandComicAssetCategory::getAssetId)
                        .distinct()
                        .count());

        OfficialComicAssetImportResultVO second = service.importOfficialAssets();

        assertEquals(new OfficialComicAssetImportResultVO(306, 0, 0, 306, 51, 105, 0), second);
        assertEquals(306, store.assets.size());
        assertEquals(105, store.categories.size());
    }

    @Test
    void refreshesChangedSourceFieldsAndOnlyBackfillsMissingStyleCategories() {
        Store store = new Store();
        OfficialComicAssetImportService service = store.service();
        service.importOfficialAssets();
        RightHandComicAsset style = store.assets.values().stream()
                .filter(asset -> "right-hand-init.sql#1".equals(asset.getCreateBy()))
                .findFirst()
                .orElseThrow();
        style.setPromptText("admin changed prompt");
        style.setIsRecommended(true);
        style.setSortOrder(999);
        style.setHiddenStylePromptJson("{\"keep\":true}");
        store.categories.removeIf(relation -> style.getId().equals(relation.getAssetId()));

        OfficialComicAssetImportResultVO result = service.importOfficialAssets();

        assertEquals(new OfficialComicAssetImportResultVO(306, 0, 1, 305, 51, 105, 2), result);
        assertTrue(style.getPromptText().startsWith("赛博朋克数字概念插画风格"));
        assertEquals(Boolean.TRUE, style.getIsRecommended());
        assertEquals(999, style.getSortOrder());
        assertEquals("{\"keep\":true}", style.getHiddenStylePromptJson());
        assertEquals(
                2L,
                store.categories.stream()
                        .filter(relation -> style.getId().equals(relation.getAssetId()))
                        .count());

        OfficialComicAssetImportResultVO afterAdminCustomisation = service.importOfficialAssets();
        assertEquals(new OfficialComicAssetImportResultVO(306, 0, 0, 306, 51, 105, 0), afterAdminCustomisation);
    }

    @Test
    void adoptsExistingUnmarkedAssetWithTheSameTypeAndNameInsteadOfDuplicating() {
        Store store = new Store();
        OfficialComicAssetImportService service = store.service();
        service.importOfficialAssets();
        RightHandComicAsset adopted = store.assets.values().stream()
                .filter(asset -> "right-hand-init.sql#1".equals(asset.getCreateBy()))
                .findFirst()
                .orElseThrow();
        adopted.setCreateBy("manual-admin");

        OfficialComicAssetImportResultVO result = service.importOfficialAssets();

        assertEquals(new OfficialComicAssetImportResultVO(306, 0, 1, 305, 51, 105, 0), result);
        assertEquals(306, store.assets.size());
        assertEquals("right-hand-init.sql#1", adopted.getCreateBy());
        assertEquals(1000L, adopted.getId());
    }

    @Test
    void migratesLegacyMarkerInPlaceWithoutDuplicatingOrLosingAdminFields() {
        Store store = new Store();
        OfficialComicAssetImportService service = store.service();
        service.importOfficialAssets();
        store.assets
                .values()
                .forEach(asset -> asset.setCreateBy(OfficialComicAssetSourceParser.LEGACY_IMPORT_MARKER_PREFIX
                        + asset.getCreateBy().substring(OfficialComicAssetSourceParser.IMPORT_MARKER_PREFIX.length())));
        RightHandComicAsset customised =
                store.assets.values().stream().findFirst().orElseThrow();
        customised.setIsRecommended(true);
        customised.setSortOrder(999);
        customised.setHiddenStylePromptJson("{\"keep\":true}");

        OfficialComicAssetImportResultVO migrated = service.importOfficialAssets();

        assertEquals(new OfficialComicAssetImportResultVO(306, 0, 306, 0, 51, 105, 0), migrated);
        assertEquals(306, store.assets.size());
        assertEquals(105, store.categories.size());
        assertTrue(store.assets.values().stream()
                .allMatch(asset -> asset.getCreateBy().startsWith("right-hand-init.sql#")));
        assertEquals(Boolean.TRUE, customised.getIsRecommended());
        assertEquals(999, customised.getSortOrder());
        assertEquals("{\"keep\":true}", customised.getHiddenStylePromptJson());
        assertEquals(new OfficialComicAssetImportResultVO(306, 0, 0, 306, 51, 105, 0), service.importOfficialAssets());
    }

    private static String minimalSource(String imageUrl, String categoryCode) {
        return "{\"sourceAssetCount\":1,\"styleCount\":1,\"styleCategoryRelationCount\":1,"
                + "\"assets\":[{\"sourceId\":1,\"assetType\":\"style\",\"assetName\":\"测试风格\","
                + "\"personalityDesc\":null,\"promptText\":\"测试提示词\",\"imageUrl\":\"" + imageUrl + "\","
                + "\"delFlag\":\"0\",\"createTime\":\"2026-03-31 00:20:17\",\"updateBy\":\"system\","
                + "\"updateTime\":\"2026-07-26 19:19:40\",\"remark\":null,"
                + "\"categoryCodes\":[\"" + categoryCode + "\"]}]}";
    }

    private static final class Store {
        private final Map<Long, RightHandComicAsset> assets = new LinkedHashMap<>();
        private final List<RightHandComicAssetCategory> categories = new ArrayList<>();
        private final RightHandComicAssetMapper assetMapper = mock(RightHandComicAssetMapper.class);
        private final RightHandComicAssetCategoryMapper categoryMapper = mock(RightHandComicAssetCategoryMapper.class);
        private long nextId = 1000L;

        private Store() {
            when(assetMapper.selectList(any())).thenAnswer(invocation -> new ArrayList<>(assets.values()));
            when(assetMapper.insert(any(RightHandComicAsset.class))).thenAnswer(invocation -> {
                RightHandComicAsset asset = invocation.getArgument(0);
                asset.setId(nextId++);
                assets.put(asset.getId(), asset);
                return 1;
            });
            when(assetMapper.updateOfficialAsset(any(RightHandComicAsset.class)))
                    .thenAnswer(invocation -> {
                        RightHandComicAsset asset = invocation.getArgument(0);
                        if (asset.getId() == null || !assets.containsKey(asset.getId())) {
                            return 0;
                        }
                        assets.put(asset.getId(), asset);
                        return 1;
                    });
            when(categoryMapper.selectList(any())).thenAnswer(invocation -> new ArrayList<>(categories));
            when(categoryMapper.insert(any(RightHandComicAssetCategory.class))).thenAnswer(invocation -> {
                categories.add(invocation.getArgument(0));
                return 1;
            });
        }

        private OfficialComicAssetImportService service() {
            return new OfficialComicAssetImportService(assetMapper, categoryMapper);
        }
    }
}
