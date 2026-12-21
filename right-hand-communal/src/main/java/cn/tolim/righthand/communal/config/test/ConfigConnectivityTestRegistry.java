package cn.tolim.righthand.communal.config.test;

import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class ConfigConnectivityTestRegistry {

    private final Map<String, ConfigConnectivityTester> testers = new HashMap<>();

    public ConfigConnectivityTestRegistry(List<ConfigConnectivityTester> testerList) {
        if (testerList != null) {
            for (ConfigConnectivityTester tester : testerList) {
                testers.put(tester.testKey(), tester);
            }
        }
    }

    public ConfigTestResult run(ConfigTestRequest req) {
        ConfigConnectivityTester tester = testers.get(req.getTestKey());
        if (tester == null) {
            throw new ServiceException(Messages.get("error.communal.config.test.config_connectivity_test_registry.1"));
        }
        long start = System.currentTimeMillis();
        ConfigTestResult result;
        try {
            result = tester.test(req);
            if (result == null) {
                result = ConfigTestResult.fail(
                        Messages.get("error.communal.config.test.config_connectivity_test_registry.2"));
            }
        } catch (Exception e) {
            log.warn(Messages.get("log.communal.config.test.config_connectivity_test_registry.1", req.getTestKey()), e);
            result = ConfigTestResult.fail(
                    Messages.get("error.communal.config.test.config_connectivity_test_registry.3"));
        }
        result.setElapsedMs(System.currentTimeMillis() - start);
        return result;
    }
}
