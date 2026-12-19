package cn.tolim.righthand.communal.integration.core.service;

import java.util.Map;

public interface ConfigService {

    String getConfigValue(String category, String configKey);

    Map<String, String> getConfigValues(String category);

    void recordStorageSynchronization(String fingerprint);
}
