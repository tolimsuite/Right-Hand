package cn.tolim.righthand.application.core.prompt.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.tolim.righthand.application.core.platform.domain.RightHandPromptLib;
import cn.tolim.righthand.application.core.platform.mapper.RightHandPromptLibMapper;
import cn.tolim.righthand.application.core.prompt.vo.OfficialPromptImportResultVO;
import cn.tolim.righthand.support.exception.ServiceException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class OfficialPromptPresetImportServiceTest {
    private final OfficialPromptPresetSqlParser parser = new OfficialPromptPresetSqlParser();

    @Test
    void parsesAllUpstreamOfficialRowsWithAdaptedCovers() {
        List<RightHandPromptLib> presets = parser.parseResource();

        assertEquals(143, presets.size());
        assertEquals(
                143, presets.stream().map(RightHandPromptLib::getId).distinct().count());
        assertTrue(presets.stream().allMatch(preset -> Long.valueOf(0L).equals(preset.getUserId())));
        Map<String, Long> categoryCounts = presets.stream()
                .collect(Collectors.groupingBy(RightHandPromptLib::getPromptType, Collectors.counting()));
        assertEquals(16L, categoryCounts.get("composition"));
        assertEquals(10L, categoryCounts.get("shot_size"));
        assertEquals(24L, categoryCounts.get("lighting"));
        assertEquals(5L, categoryCounts.get("lens_type"));
        assertEquals(
                134L,
                presets.stream()
                        .filter(preset -> "0".equals(preset.getStatus()))
                        .count());
        assertEquals(
                9L,
                presets.stream()
                        .filter(preset -> "1".equals(preset.getStatus()))
                        .count());

        RightHandPromptLib first = presets.get(0);
        assertEquals(77L, first.getId());
        assertEquals("composition", first.getPromptType());
        assertEquals("三分构图", first.getPromptName());
        assertEquals("三分法构图，主体置于三分线交点，画面均衡，视觉重心自然。", first.getPromptContent());
        assertEquals("/profile/aid/storyboard/img/2026/06/07/2_05三分法.jpg", first.getCoverUrl());
        assertEquals("right-hand-init.sql#77", first.getCreateBy());
        assertEquals(1L, first.getSortOrder());
        assertEquals("0", first.getStatus());
        assertEquals("0", first.getDelFlag());

        RightHandPromptLib spacedCover = presets.stream()
                .filter(preset -> "前景层".equals(preset.getPromptName()))
                .findFirst()
                .orElseThrow();
        assertEquals("/profile/aid/storyboard/img/2026/06/07/3_04%20前景层.jpg", spacedCover.getCoverUrl());
        RightHandPromptLib withoutCover = presets.stream()
                .filter(preset -> "三角构图".equals(preset.getPromptName()))
                .findFirst()
                .orElseThrow();
        assertNull(withoutCover.getCoverUrl());
        RightHandPromptLib videoCover = presets.stream()
                .filter(preset -> preset.getId() == 300L)
                .findFirst()
                .orElseThrow();
        assertEquals("/profile/aid/storyboard/video/2026/06/10/慢镜头.mp4", videoCover.getCoverUrl());
    }

    @Test
    void rejectsMalformedSourceRows() {
        ServiceException failure =
                assertThrows(ServiceException.class, () -> parser.parse(new StringReader("not a prompt row\n")));
        assertTrue(failure.getMessage().contains("1"));
    }

    @Test
    void importsOnceAndIsIdempotentOnRepeat() {
        RightHandPromptLibMapper mapper = mock(RightHandPromptLibMapper.class);
        Map<String, RightHandPromptLib> stored = new LinkedHashMap<>();
        long[] nextId = {1000L};
        when(mapper.selectList(any())).thenAnswer(invocation -> new ArrayList<>(stored.values()));
        when(mapper.insert(any(RightHandPromptLib.class))).thenAnswer(invocation -> {
            RightHandPromptLib preset = invocation.getArgument(0);
            preset.setId(nextId[0]++);
            stored.put(preset.getCreateBy(), preset);
            return 1;
        });
        when(mapper.updateOfficialPreset(any(RightHandPromptLib.class))).thenAnswer(invocation -> {
            RightHandPromptLib preset = invocation.getArgument(0);
            RightHandPromptLib existing = stored.get(preset.getCreateBy());
            if (existing == null || !Long.valueOf(0L).equals(existing.getUserId())) {
                return 0;
            }
            stored.put(preset.getCreateBy(), preset);
            return 1;
        });
        OfficialPromptPresetImportService service = new OfficialPromptPresetImportService(mapper);

        OfficialPromptImportResultVO firstImport = service.importOfficialPresets();

        assertEquals(new OfficialPromptImportResultVO(143, 143, 0, 0), firstImport);
        assertEquals(143, stored.size());
        verify(mapper, times(143)).insert(any(RightHandPromptLib.class));
        verify(mapper, never()).updateOfficialPreset(any());

        OfficialPromptImportResultVO secondImport = service.importOfficialPresets();

        assertEquals(new OfficialPromptImportResultVO(143, 0, 0, 143), secondImport);
        assertEquals(143, stored.size());
        verify(mapper, times(143)).insert(any(RightHandPromptLib.class));
        verify(mapper, never()).updateOfficialPreset(any());
    }

    @Test
    void updatesChangedOfficialPresetByExistingId() {
        RightHandPromptLibMapper mapper = mock(RightHandPromptLibMapper.class);
        List<RightHandPromptLib> existingRows =
                parser.parseResource().stream().map(copyWithId()).collect(Collectors.toList());
        RightHandPromptLib changed = existingRows.get(0);
        changed.setPromptContent("管理员改过的内容");
        changed.setPromptContentEn("stale translation");
        when(mapper.selectList(any())).thenReturn(existingRows);
        when(mapper.updateOfficialPreset(any(RightHandPromptLib.class))).thenReturn(1);
        OfficialPromptPresetImportService service = new OfficialPromptPresetImportService(mapper);

        OfficialPromptImportResultVO result = service.importOfficialPresets();

        assertEquals(new OfficialPromptImportResultVO(143, 0, 1, 142), result);
        ArgumentCaptor<RightHandPromptLib> captor = ArgumentCaptor.forClass(RightHandPromptLib.class);
        verify(mapper).updateOfficialPreset(captor.capture());
        RightHandPromptLib updated = captor.getValue();
        assertEquals(1000L, updated.getId());
        assertEquals("三分法构图，主体置于三分线交点，画面均衡，视觉重心自然。", updated.getPromptContent());
        assertNull(updated.getPromptContentEn());
        verify(mapper, never()).insert(any(RightHandPromptLib.class));
    }

    @Test
    void refusesToTouchRowsMarkedAsPrivateData() {
        RightHandPromptLibMapper mapper = mock(RightHandPromptLibMapper.class);
        RightHandPromptLib privateRow = new RightHandPromptLib();
        privateRow.setId(900L);
        privateRow.setUserId(88L);
        privateRow.setCreateBy("aid-init.sql#77");
        when(mapper.selectList(any())).thenReturn(List.of(privateRow));
        OfficialPromptPresetImportService service = new OfficialPromptPresetImportService(mapper);

        ServiceException failure = assertThrows(ServiceException.class, service::importOfficialPresets);

        assertTrue(failure.getMessage().contains("right-hand-init.sql#77"));
        verify(mapper, never()).insert(any(RightHandPromptLib.class));
        verify(mapper, never()).updateOfficialPreset(any());
    }

    @Test
    void migratesLegacyOfficialMarkerInPlaceWithoutDuplicating() {
        RightHandPromptLibMapper mapper = mock(RightHandPromptLibMapper.class);
        List<RightHandPromptLib> existingRows =
                parser.parseResource().stream().map(copyWithId()).collect(Collectors.toList());
        existingRows.forEach(row -> row.setCreateBy(OfficialPromptPresetSqlParser.LEGACY_PRESET_MARKER_PREFIX
                + row.getCreateBy().substring(OfficialPromptPresetSqlParser.PRESET_MARKER_PREFIX.length())));
        when(mapper.selectList(any())).thenReturn(existingRows);
        when(mapper.updateOfficialPreset(any(RightHandPromptLib.class))).thenReturn(1);

        OfficialPromptImportResultVO result = new OfficialPromptPresetImportService(mapper).importOfficialPresets();

        assertEquals(new OfficialPromptImportResultVO(143, 0, 143, 0), result);
        ArgumentCaptor<RightHandPromptLib> captor = ArgumentCaptor.forClass(RightHandPromptLib.class);
        verify(mapper, times(143)).updateOfficialPreset(captor.capture());
        assertTrue(
                captor.getAllValues().stream().allMatch(row -> row.getCreateBy().startsWith("right-hand-init.sql#")));
        verify(mapper, never()).insert(any(RightHandPromptLib.class));
    }

    private static Function<RightHandPromptLib, RightHandPromptLib> copyWithId() {
        long[] id = {1000L};
        return preset -> {
            RightHandPromptLib copy = new RightHandPromptLib();
            copy.setId(id[0]++);
            copy.setUserId(preset.getUserId());
            copy.setPromptType(preset.getPromptType());
            copy.setPromptName(preset.getPromptName());
            copy.setPromptContent(preset.getPromptContent());
            copy.setPromptContentEn(preset.getPromptContentEn());
            copy.setCoverUrl(preset.getCoverUrl());
            copy.setSortOrder(preset.getSortOrder());
            copy.setVersion(preset.getVersion());
            copy.setStatus(preset.getStatus());
            copy.setDelFlag(preset.getDelFlag());
            copy.setCreateBy(preset.getCreateBy());
            copy.setCreateTime(preset.getCreateTime());
            copy.setUpdateBy(preset.getUpdateBy());
            copy.setUpdateTime(preset.getUpdateTime());
            copy.setRemark(preset.getRemark());
            return copy;
        };
    }
}
