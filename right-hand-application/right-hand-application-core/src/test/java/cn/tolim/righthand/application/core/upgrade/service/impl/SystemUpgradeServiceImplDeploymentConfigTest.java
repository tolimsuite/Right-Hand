package cn.tolim.righthand.application.core.upgrade.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.application.core.upgrade.client.UpdaterClient;
import cn.tolim.righthand.application.core.upgrade.constant.UpgradeConfigKeys;
import cn.tolim.righthand.application.core.upgrade.dto.DeploymentConfigSaveDto;
import cn.tolim.righthand.application.core.upgrade.dto.DeploymentConfigTestDto;
import cn.tolim.righthand.application.core.upgrade.dto.DeploymentConfigVo;
import cn.tolim.righthand.application.core.upgrade.dto.UpdaterStatusVo;
import cn.tolim.righthand.application.core.upgrade.gateway.OfficialGatewayConfigProvider;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.integration.core.service.ConfigService;
import cn.tolim.righthand.support.exception.ServiceException;
import com.alibaba.fastjson2.JSONObject;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class SystemUpgradeServiceImplDeploymentConfigTest {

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

    private UpdaterStatusVo updaterStatus;

    @BeforeEach
    void setUp() {
        service = new SystemUpgradeServiceImpl(
                rightHandConfigService, configService, updaterClient, officialGatewayConfigProvider, redisCache);
        ReflectionTestUtils.setField(service, "packagedProductVersion", "0.1.0-beta.1");
        org.mockito.Mockito.lenient()
                .when(configService.getConfigValues(UpgradeConfigKeys.CATEGORY_SYSTEM_UPGRADE))
                .thenReturn(new HashMap<>());
        updaterStatus = new UpdaterStatusVo();
        updaterStatus.setReady(true);
        updaterStatus.setDeploymentConfig(new DeploymentConfigVo());
        org.mockito.Mockito.lenient().when(updaterClient.detect()).thenReturn(updaterStatus);
    }

    @Test
    void postgresConnectionFieldsMapToSupportedUpdaterKeysWithoutLegacyKeys() {
        DeploymentConfigSaveDto dto = postgresConfig();
        dto.setConfigPath("/data/right-hand/config/.env");
        dto.setComposeProfiles("redis");

        service.applyDeploymentConfig(dto);

        JSONObject task = capturedTask();
        assertEquals("CONFIG_APPLY", task.getString("action"));
        JSONObject values = task.getJSONObject("configValues");
        assertEquals("postgres.internal", values.getString("DB_HOST"));
        assertEquals("5432", values.getString("DB_PORT"));
        assertEquals("right_hand", values.getString("DB_NAME"));
        assertEquals("right_hand", values.getString("DB_USERNAME"));
        assertEquals("test-db-password", values.getString("DB_PASSWORD"));
        assertEquals("redis", values.getString("COMPOSE_PROFILES"));
        assertEquals(
                Set.of("DB_HOST", "DB_PORT", "DB_NAME", "DB_USERNAME", "DB_PASSWORD", "COMPOSE_PROFILES"),
                values.keySet());
    }

    @Test
    void existingLegacyUpdaterValuesRemainReadableAndAreNotResubmitted() {
        DeploymentConfigVo reported = new DeploymentConfigVo();
        Map<String, String> values = new LinkedHashMap<>();
        values.put("DB_HOST", "postgres.internal");
        values.put("DB_PORT", "5432");
        values.put("DB_NAME", "right_hand");
        values.put("DB_USERNAME", "right_hand");
        values.put("COMPOSE_PROFILES", "mysql,redis");
        values.put("MYSQL_PORT", "3306");
        values.put("MYSQL_BUFFER_POOL", "512M");
        reported.setValues(values);
        reported.setConfiguredSecrets(List.of("DB_PASSWORD", "MYSQL_ROOT_PASSWORD"));
        updaterStatus.setDeploymentConfig(reported);

        assertSame(reported, service.getDeploymentConfig());
        assertEquals("3306", service.getDeploymentConfig().getValues().get("MYSQL_PORT"));
        assertEquals(
                List.of("DB_PASSWORD", "MYSQL_ROOT_PASSWORD"),
                service.getDeploymentConfig().getConfiguredSecrets());

        DeploymentConfigSaveDto dto = postgresConfig();
        dto.setComposeProfiles("mysql,redis");
        service.applyDeploymentConfig(dto);

        JSONObject submitted = capturedTask().getJSONObject("configValues");
        assertEquals("mysql,redis", submitted.getString("COMPOSE_PROFILES"));
        assertTrue(submitted.keySet().stream().noneMatch(key -> key.startsWith("MYSQL_")));
        assertFalse(submitted.containsKey("MYSQL_ROOT_PASSWORD"));
        assertFalse(submitted.containsKey("MYSQL_MAX_CONNECTIONS"));
    }

    @Test
    void saveDtoExposesOnlyPostgresDatabaseFields() {
        Set<String> names = Arrays.stream(DeploymentConfigSaveDto.class.getDeclaredFields())
                .map(Field::getName)
                .collect(Collectors.toSet());

        assertTrue(names.containsAll(Set.of("dbHost", "dbPort", "dbName", "dbUsername", "dbPassword")));
        assertTrue(
                names.stream().noneMatch(name -> name.toLowerCase(Locale.ROOT).contains("mysql")));
    }

    @Test
    void legacyMysqlDiagnosticTargetIsRejected() {
        DeploymentConfigTestDto dto = new DeploymentConfigTestDto();
        dto.setTargets(List.of("mysql"));

        assertThrows(ServiceException.class, () -> service.testDeploymentConfig(dto));

        verify(updaterClient, never()).submitTask(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void supportedStructureDiagnosticCarriesPostgresFieldsWithoutLegacyTarget() {
        DeploymentConfigTestDto dto = postgresTestConfig(List.of("config"));
        dto.setConfigPath("/data/right-hand/config/.env");

        service.testDeploymentConfig(dto);

        JSONObject task = capturedTask();
        assertEquals("CONFIG_TEST", task.getString("action"));
        assertEquals("config", task.getJSONArray("testTargets").getString(0));
        assertEquals(1, task.getJSONArray("testTargets").size());
        JSONObject values = task.getJSONObject("configValues");
        assertEquals("postgres.internal", values.getString("DB_HOST"));
        assertEquals("5432", values.getString("DB_PORT"));
        assertEquals("right_hand", values.getString("DB_NAME"));
        assertEquals("right_hand", values.getString("DB_USERNAME"));
        assertEquals("test-db-password", values.getString("DB_PASSWORD"));
        assertTrue(values.keySet().stream().noneMatch(key -> key.startsWith("MYSQL_")));
        verify(updaterClient).submitTask(task);
    }

    private static DeploymentConfigSaveDto postgresConfig() {
        DeploymentConfigSaveDto dto = new DeploymentConfigSaveDto();
        dto.setDbHost("postgres.internal");
        dto.setDbPort("5432");
        dto.setDbName("right_hand");
        dto.setDbUsername("right_hand");
        dto.setDbPassword("test-db-password");
        return dto;
    }

    private static DeploymentConfigTestDto postgresTestConfig(List<String> targets) {
        DeploymentConfigTestDto dto = new DeploymentConfigTestDto();
        dto.setTargets(targets);
        dto.setDbHost("postgres.internal");
        dto.setDbPort("5432");
        dto.setDbName("right_hand");
        dto.setDbUsername("right_hand");
        dto.setDbPassword("test-db-password");
        return dto;
    }

    private JSONObject capturedTask() {
        ArgumentCaptor<JSONObject> captor = ArgumentCaptor.forClass(JSONObject.class);
        verify(updaterClient).submitTask(captor.capture());
        return captor.getValue();
    }
}
