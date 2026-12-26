package cn.tolim.righthand.application.core.heart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.support.exception.ServiceException;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class HeartRegistrySyncServiceTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final HeartModelRouteService routes = mock(HeartModelRouteService.class);
    private final IRightHandAiModelService models = mock(IRightHandAiModelService.class);
    private final IRightHandConfigService configs = mock(IRightHandConfigService.class);
    private final HeartRegistrySyncService service = new HeartRegistrySyncService(routes, models, configs, mapper);

    @Test
    void reportsNeverSyncedWithoutInventingDiffs() throws Exception {
        when(routes.currentCatalog())
                .thenReturn(
                        catalog("v1-aaaa", route("tencent:a", "{\"max_duration_ms\":1000}"), route("tencent:b", "{}")));
        when(configs.getConfigValue(
                        eq(HeartRegistrySyncService.CONFIG_CATEGORY), eq(HeartRegistrySyncService.CONFIG_NAME)))
                .thenReturn(null);
        when(models.list(org.mockito.ArgumentMatchers.<Wrapper<RightHandAiModel>>any()))
                .thenReturn(List.of(model(1L, "m-a", "tencent:a"), model(2L, "m-old", "tencent:removed")));

        HeartRegistrySyncService.HeartRegistrySyncStatus status = service.status();

        assertEquals("NEVER_SYNCED", status.status());
        assertNull(status.lastSyncedVersion());
        assertNull(status.lastSyncedAt());
        assertFalse(status.versionMatches());
        assertEquals(0, status.baselineRouteCount());
        assertEquals(0, status.counts().added());
        assertEquals(0, status.counts().changed());
        assertEquals(0, status.counts().removed());
        assertEquals(1, status.counts().removedBindings());
        assertEquals(1, status.counts().unbound());
        assertEquals(1, status.removedBindings().size());
        assertEquals("tencent:removed", status.removedBindings().get(0).heartRouteKey());
        assertTrue(status.diffs().added().isEmpty());
        assertTrue(status.diffs().changed().isEmpty());
        assertTrue(status.diffs().removed().isEmpty());
    }

    @Test
    void confirmStoresOnlyVersionAndDigestsAndNeverTouchesModelFields() throws Exception {
        when(routes.currentCatalog())
                .thenReturn(
                        catalog("v1-aaaa", route("tencent:a", "{\"max_duration_ms\":1000}"), route("tencent:b", "{}")));
        when(models.list(org.mockito.ArgumentMatchers.<Wrapper<RightHandAiModel>>any()))
                .thenReturn(List.of(model(1L, "m-a", "tencent:a"), model(2L, "m-b", "tencent:b")));
        AtomicReference<String> saved = new AtomicReference<>();
        doAnswer(invocation -> {
                    saved.set(invocation.getArgument(2));
                    return null;
                })
                .when(configs)
                .upsertConfigValue(anyString(), anyString(), anyString());

        HeartRegistrySyncService.HeartRegistrySyncStatus status = service.confirm();

        assertEquals("SYNCED", status.status());
        assertTrue(status.versionMatches());
        assertEquals("v1-aaaa", status.lastSyncedVersion());
        assertNotNull(status.lastSyncedAt());
        assertEquals(2, status.baselineRouteCount());
        assertEquals(0, status.counts().added());
        assertEquals(0, status.counts().changed());
        assertEquals(0, status.counts().removed());
        verify(configs)
                .upsertConfigValue(
                        eq(HeartRegistrySyncService.CONFIG_CATEGORY),
                        eq(HeartRegistrySyncService.CONFIG_NAME),
                        anyString());
        verify(configs, never()).upsertConfigValue(eq("other"), anyString(), anyString());
        verify(models, never()).updateById(any());
        verify(models, never()).insertRightHandAiModel(any());

        String snapshotJson = saved.get();
        JsonNode snapshot = mapper.readTree(snapshotJson);
        assertEquals("v1-aaaa", snapshot.path("version").asText());
        assertEquals(2, snapshot.path("routeDigests").size());
        assertTrue(snapshot.path("routeDigests").has("tencent:a"));
        assertNotNull(snapshot.path("routeDigests").get("tencent:a").asText());
        assertFalse(snapshotJson.contains("max_duration_ms"));
        assertFalse(snapshotJson.contains("capabilityDefinitions"));
        assertFalse(snapshotJson.contains("capabilities"));
    }

    @Test
    void computesAddedChangedRemovedAgainstRecordedBaseline() throws Exception {
        when(routes.currentCatalog())
                .thenReturn(
                        catalog("v1-aaaa", route("tencent:a", "{\"max_duration_ms\":1000}"), route("tencent:b", "{}")));
        when(models.list(org.mockito.ArgumentMatchers.<Wrapper<RightHandAiModel>>any()))
                .thenReturn(List.of(model(1L, "m-a", "tencent:a"), model(2L, "m-b", "tencent:b")));
        AtomicReference<String> saved = new AtomicReference<>();
        when(configs.getConfigValue(anyString(), anyString())).thenAnswer(invocation -> saved.get());
        doAnswer(invocation -> {
                    saved.set(invocation.getArgument(2));
                    return null;
                })
                .when(configs)
                .upsertConfigValue(anyString(), anyString(), anyString());

        assertEquals("SYNCED", service.confirm().status());

        when(routes.currentCatalog())
                .thenReturn(
                        catalog("v2-bbbb", route("tencent:a", "{\"max_duration_ms\":2000}"), route("tencent:c", "{}")));
        HeartRegistrySyncService.HeartRegistrySyncStatus status = service.status();

        assertEquals("DIFF", status.status());
        assertFalse(status.versionMatches());
        assertEquals("v2-bbbb", status.heartVersion());
        assertEquals("v1-aaaa", status.lastSyncedVersion());
        assertEquals(1, status.counts().added());
        assertEquals(1, status.counts().changed());
        assertEquals(1, status.counts().removed());
        assertEquals(1, status.counts().unbound());
        assertEquals(1, status.counts().removedBindings());
        assertEquals("tencent:c", status.diffs().added().get(0).routeKey());
        assertEquals("tencent:b", status.diffs().removed().get(0).routeKey());
        assertEquals("tencent:a", status.diffs().changed().get(0).routeKey());
        assertEquals(List.of(1L), status.diffs().changed().get(0).modelIds());
        assertEquals(List.of("m-a"), status.diffs().changed().get(0).modelNames());
        assertEquals("tencent:b", status.removedBindings().get(0).heartRouteKey());
        assertEquals(2L, status.removedBindings().get(0).modelId());
        verify(models, never()).updateById(any());
        verify(models, never()).deleteRightHandAiModelById(any());
    }

    @Test
    void confirmStoresLastRevisionForIncrementalSync() throws Exception {
        when(routes.currentCatalog())
                .thenReturn(catalog("v1-aaaa", 5, route("tencent:a", "{}"), route("tencent:b", "{}")));
        when(models.list(org.mockito.ArgumentMatchers.<Wrapper<RightHandAiModel>>any()))
                .thenReturn(List.of(model(1L, "m-a", "tencent:a"), model(2L, "m-b", "tencent:b")));
        AtomicReference<String> saved = new AtomicReference<>();
        doAnswer(invocation -> {
                    saved.set(invocation.getArgument(2));
                    return null;
                })
                .when(configs)
                .upsertConfigValue(anyString(), anyString(), anyString());

        HeartRegistrySyncService.HeartRegistrySyncStatus status = service.confirm();

        assertEquals(5, status.heartRevision());
        assertEquals(5, status.lastSyncedRevision());
        assertTrue(status.revisionMatches());
        assertEquals(5, mapper.readTree(saved.get()).path("lastRevision").asInt());
    }

    @Test
    void appliesRevisionDeltaToBaselineInsteadOfFullCatalogScan() throws Exception {
        when(routes.currentCatalog())
                .thenReturn(catalog("v1-aaaa", 5, route("tencent:a", "{}"), route("tencent:b", "{}")));
        when(models.list(org.mockito.ArgumentMatchers.<Wrapper<RightHandAiModel>>any()))
                .thenReturn(List.of(model(1L, "m-a", "tencent:a")));
        AtomicReference<String> saved = new AtomicReference<>();
        when(configs.getConfigValue(anyString(), anyString())).thenAnswer(invocation -> saved.get());
        doAnswer(invocation -> {
                    saved.set(invocation.getArgument(2));
                    return null;
                })
                .when(configs)
                .upsertConfigValue(anyString(), anyString(), anyString());
        assertEquals("SYNCED", service.confirm().status());

        when(routes.currentCatalog())
                .thenReturn(catalog(
                        "v2-bbbb", 7, route("tencent:a", "{\"max_duration_ms\":2000}"), route("tencent:c", "{}")));
        when(routes.registryRevisionDelta(5))
                .thenReturn(new HeartRegistryRevisionDelta(
                        7,
                        List.of(
                                new HeartRegistryRevisionDelta.Change(6, "tencent:c", "created"),
                                new HeartRegistryRevisionDelta.Change(7, "tencent:a", "updated"))));

        HeartRegistrySyncService.HeartRegistrySyncStatus status = service.status();

        assertEquals("DIFF", status.status());
        assertEquals(7, status.heartRevision());
        assertEquals(5, status.lastSyncedRevision());
        assertFalse(status.revisionMatches());
        assertEquals(1, status.counts().added());
        assertEquals(1, status.counts().changed());
        assertEquals(1, status.counts().removed());
        assertEquals("tencent:c", status.diffs().added().get(0).routeKey());
        assertEquals("tencent:a", status.diffs().changed().get(0).routeKey());
        assertEquals("tencent:b", status.diffs().removed().get(0).routeKey());
        verify(routes).registryRevisionDelta(5);
    }

    @Test
    void rejectsMalformedStoredBaselineInsteadOfPretendingSync() {
        when(routes.currentCatalog()).thenReturn(catalog("v1-aaaa", route("tencent:a", "{}")));
        when(configs.getConfigValue(anyString(), anyString())).thenReturn("not-json");
        when(models.list(org.mockito.ArgumentMatchers.<Wrapper<RightHandAiModel>>any()))
                .thenReturn(List.of());

        ServiceException error = assertThrows(ServiceException.class, service::status);

        assertTrue(error.getMessage().contains("基线"));
    }

    private HeartRouteCatalog catalog(String version, HeartRouteView... views) {
        return catalog(version, null, views);
    }

    private HeartRouteCatalog catalog(String version, Integer revision, HeartRouteView... views) {
        HeartRouteCatalog catalog = new HeartRouteCatalog();
        catalog.setVersion(version);
        catalog.setRegistryVersion(version);
        catalog.setRegistryRevision(revision);
        catalog.setUpdatedAt("2026-12-25T00:00:00Z");
        catalog.setSource("config");
        catalog.setModels(new ArrayList<>(List.of(views)));
        catalog.setCount(views.length);
        return catalog;
    }

    private HeartRouteView route(String routeKey, String capabilityJson) {
        HeartRouteView view = new HeartRouteView();
        view.setRouteKey(routeKey);
        view.setProvider(routeKey.substring(0, routeKey.indexOf(':')));
        view.setModelName(routeKey.substring(routeKey.indexOf(':') + 1));
        view.setDisplayName(routeKey);
        view.setHarnessProduct("tokenhub.video");
        view.setStatus("active");
        try {
            view.setCapabilities(mapper.readTree(capabilityJson));
            view.setCapabilityDefinitions(mapper.readTree("[]"));
        } catch (Exception invalid) {
            throw new IllegalStateException(invalid);
        }
        return view;
    }

    private static RightHandAiModel model(Long id, String code, String heartRouteKey) {
        RightHandAiModel model = new RightHandAiModel();
        model.setId(id);
        model.setModelCode(code);
        model.setModelName(code);
        model.setHeartRouteKey(heartRouteKey);
        model.setDelFlag("0");
        return model;
    }
}
