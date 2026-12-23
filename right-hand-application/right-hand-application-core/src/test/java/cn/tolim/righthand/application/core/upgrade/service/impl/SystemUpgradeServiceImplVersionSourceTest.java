package cn.tolim.righthand.application.core.upgrade.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.application.core.upgrade.client.UpdaterClient;
import cn.tolim.righthand.application.core.upgrade.constant.UpgradeConfigKeys;
import cn.tolim.righthand.application.core.upgrade.dto.DocLinksVo;
import cn.tolim.righthand.application.core.upgrade.dto.UpdaterStatusVo;
import cn.tolim.righthand.application.core.upgrade.dto.UpgradeSourceSaveDto;
import cn.tolim.righthand.application.core.upgrade.dto.UpgradeSourceSettingVo;
import cn.tolim.righthand.application.core.upgrade.dto.UpgradeStatusVo;
import cn.tolim.righthand.application.core.upgrade.gateway.OfficialGatewayConfig;
import cn.tolim.righthand.application.core.upgrade.gateway.OfficialGatewayConfigProvider;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.integration.core.service.ConfigService;
import cn.tolim.righthand.support.exception.ServiceException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class SystemUpgradeServiceImplVersionSourceTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static final String CURRENT_VERSION = "0.1.0-beta.1";

    private static KeyPair signingKey;

    private static String publicKeyBase64;

    @Mock
    private IRightHandConfigService rightHandConfigService;

    @Mock
    private ConfigService configService;

    @Mock
    private UpdaterClient updaterClient;

    @Mock
    private OfficialGatewayConfigProvider officialGatewayConfigProvider;

    @Mock
    private RedisCache redisCache;

    private SystemUpgradeServiceImpl service;

    private Map<String, String> upgradeConfig;

    private UpdaterStatusVo updaterStatus;

    @BeforeAll
    static void generateSigningKey() throws Exception {
        signingKey = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        byte[] encoded = signingKey.getPublic().getEncoded();
        publicKeyBase64 =
                Base64.getEncoder().encodeToString(Arrays.copyOfRange(encoded, encoded.length - 32, encoded.length));
    }

    @BeforeEach
    void setUp() {
        service = new SystemUpgradeServiceImpl(
                rightHandConfigService, configService, updaterClient, officialGatewayConfigProvider, redisCache);
        ReflectionTestUtils.setField(service, "packagedProductVersion", CURRENT_VERSION);
        ReflectionTestUtils.setField(service, "manifestPublicKey", publicKeyBase64);
        upgradeConfig = new HashMap<>();
        org.mockito.Mockito.lenient()
                .when(configService.getConfigValues(UpgradeConfigKeys.CATEGORY_SYSTEM_UPGRADE))
                .thenAnswer(invocation -> upgradeConfig);
        org.mockito.Mockito.lenient()
                .when(officialGatewayConfigProvider.getConfig())
                .thenReturn(new OfficialGatewayConfig());
        updaterStatus = new UpdaterStatusVo();
        updaterStatus.setStatus(UpdaterClient.STATUS_AVAILABLE);
        updaterStatus.setVersion("1.4.0");
        updaterStatus.setReady(true);
        org.mockito.Mockito.lenient().when(updaterClient.detect()).thenReturn(updaterStatus);
    }

    @Test
    void noUpdateSourceReportsUnavailableAndKeepsUpdaterStatusIndependent() {
        UpgradeStatusVo status = service.getStatus(true);

        assertEquals(CURRENT_VERSION, status.getCurrentVersion());
        assertNull(status.getLatestVersion());
        assertFalse(status.isHasUpdate());
        assertEquals("未配置 RightHand 更新源", status.getCheckError());
        assertNull(status.getManifestUrl());
        assertNull(status.getLatestChannel());
        assertNull(status.getReleaseNotes());
        assertNull(status.getDocsUrl());
        assertNull(status.getPromptDocsUrl());
        assertNull(status.getPublishedAt());
        assertNull(status.getGiteeReleaseUrl());
        assertNull(status.getGithubReleaseUrl());
        assertNull(status.getUpdaterDownloadUrl());
        assertNull(status.getMinimumVersion());
        assertFalse(status.isBelowMinimumVersion());
        assertEquals("1.4.0", status.getUpdater().getVersion());
        assertEquals(UpdaterClient.STATUS_AVAILABLE, status.getUpdater().getStatus());
        assertTrue(status.getUpdater().isReady());
    }

    @Test
    void savedLegacyAidStudioManifestUrlIsIgnoredWithMigrationHint() {
        upgradeConfig.put(UpgradeConfigKeys.KEY_MANIFEST_URL, "https://cdn.aidstudio.com.cn/aid/release/latest.json");
        upgradeConfig.put(
                UpgradeConfigKeys.KEY_UPDATER_DOWNLOAD_URL, "https://gitee.com/gzxx-2025/aid-studio/releases");
        service.setManifestBodyFetcher(url -> {
            throw new AssertionError("legacy AID URL must not be fetched: " + url);
        });

        UpgradeStatusVo status = service.getStatus(true);

        assertNull(status.getLatestVersion());
        assertFalse(status.isHasUpdate());
        assertNull(status.getManifestUrl());
        assertNull(status.getLatestChannel());
        assertNull(status.getReleaseNotes());
        assertNull(status.getDocsUrl());
        assertNull(status.getPromptDocsUrl());
        assertTrue(status.getCheckError().contains("旧 AID Studio 更新源"));
        assertTrue(status.getCheckError().contains("RightHand"));
        assertNull(status.getUpdaterDownloadUrl());
        assertEquals("1.4.0", status.getUpdater().getVersion());

        UpgradeSourceSettingVo source = service.getUpgradeSource();
        assertNull(source.getManifestUrl());
        assertNull(source.getUpdaterDownloadUrl());
    }

    @Test
    void savingLegacyAidStudioManifestUrlIsRejected() {
        UpgradeSourceSaveDto dto = new UpgradeSourceSaveDto();
        dto.setManifestUrl("https://gitee.com/gzxx-2025/aid-studio/raw/master/release/latest.json");

        assertThrows(ServiceException.class, () -> service.saveUpgradeSource(dto));

        verify(rightHandConfigService, never()).upsertConfigValue(anyString(), anyString(), anyString());
    }

    @Test
    void nonRightHandProductManifestIsRejectedRegardlessOfHigherVersion() throws Exception {
        upgradeConfig.put(UpgradeConfigKeys.KEY_MANIFEST_URL, "https://releases.example.com/latest.json");
        String body = signedManifest(manifestFields("AID", "9.9.9"));
        service.setManifestBodyFetcher(url -> body);

        UpgradeStatusVo status = service.getStatus(true);

        assertNull(status.getLatestVersion());
        assertFalse(status.isHasUpdate());
        assertEquals("更新清单不属于 RightHand，已忽略", status.getCheckError());
        assertNull(status.getLatestChannel());
        assertNull(status.getReleaseNotes());
        assertNull(status.getDocsUrl());
        assertNull(status.getGiteeReleaseUrl());
        assertNull(status.getGithubReleaseUrl());
    }

    @Test
    void signedRightHandManifestWithHigherVersionEnablesUpdate() throws Exception {
        String manifestUrl = "https://releases.example.com/right-hand/latest.json";
        upgradeConfig.put(UpgradeConfigKeys.KEY_MANIFEST_URL, manifestUrl);
        Map<String, Object> fields = manifestFields("RightHand", "0.2.0");
        String body = signedManifest(fields);
        service.setManifestBodyFetcher(url -> body);

        UpgradeStatusVo status = service.getStatus(true);

        assertTrue(status.isHasUpdate());
        assertEquals("0.2.0", status.getLatestVersion());
        assertEquals("stable", status.getLatestChannel());
        assertEquals("RightHand 0.2.0 release notes", status.getReleaseNotes());
        assertEquals("https://docs.right-hand.example/guide", status.getDocsUrl());
        assertEquals("https://docs.right-hand.example/prompts", status.getPromptDocsUrl());
        assertEquals("https://github.com/right-hand/releases/tag/v0.2.0", status.getGithubReleaseUrl());
        assertNull(status.getGiteeReleaseUrl());
        assertEquals("2026-12-23 10:00:00", status.getPublishedAt());
        assertEquals(manifestUrl, status.getManifestUrl());
        assertNull(status.getCheckError());
        assertEquals("1.4.0", status.getUpdater().getVersion());
        assertEquals(UpdaterClient.STATUS_AVAILABLE, status.getUpdater().getStatus());

        DocLinksVo links = service.getDocLinks();
        assertEquals("https://docs.right-hand.example/guide", links.getDocsUrl());
        assertEquals("https://docs.right-hand.example/prompts", links.getPromptDocsUrl());
    }

    @Test
    void docLinksAreEmptyWithoutARightHandManifestEvenIfRedisHasLegacyDocs() {
        upgradeConfig.put(UpgradeConfigKeys.KEY_MANIFEST_URL, "https://cdn.aidstudio.com.cn/aid/release/latest.json");
        service.getStatus(true);

        DocLinksVo links = service.getDocLinks();

        assertNull(links.getDocsUrl());
        assertNull(links.getPromptDocsUrl());
        verify(redisCache, never()).getCacheObject(anyString());
    }

    private static Map<String, Object> manifestFields(String product, String version) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("schemaVersion", 2);
        fields.put("product", product);
        fields.put("productVersion", version);
        fields.put("channel", "stable");
        fields.put("publishedAt", "2026-12-23 10:00:00");
        fields.put("releaseNotes", "RightHand 0.2.0 release notes");
        fields.put("docsUrl", "https://docs.right-hand.example/guide");
        fields.put("promptDocsUrl", "https://docs.right-hand.example/prompts");
        Map<String, Object> pages = new LinkedHashMap<>();
        pages.put("github", "https://github.com/right-hand/releases/tag/v0.2.0");
        fields.put("releasePages", pages);
        return fields;
    }

    private static String signedManifest(Map<String, Object> fields) throws Exception {
        ObjectNode payload = JSON.valueToTree(fields);
        byte[] payloadBytes = JSON.writeValueAsBytes(payload);
        Signature signer = Signature.getInstance("Ed25519");
        signer.initSign(signingKey.getPrivate());
        signer.update(payloadBytes);
        byte[] signatureBytes = signer.sign();

        ObjectNode root = payload.deepCopy();
        ObjectNode signature = JSON.createObjectNode();
        signature.put("algorithm", "Ed25519");
        signature.put("payload", Base64.getEncoder().encodeToString(payloadBytes));
        signature.put("value", Base64.getEncoder().encodeToString(signatureBytes));
        root.set("signature", signature);
        return JSON.writeValueAsString(root);
    }
}
