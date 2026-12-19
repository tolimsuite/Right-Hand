package cn.tolim.righthand.communal.config.test;

import cn.tolim.righthand.support.exception.ServiceException;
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
            throw new ServiceException("不支持的测试类型");
        }
        long start = System.currentTimeMillis();
        ConfigTestResult result;
        try {
            result = tester.test(req);
            if (result == null) {
                result = ConfigTestResult.fail("测试无返回结果");
            }
        } catch (Exception e) {
            log.warn("配置连通性测试执行异常, testKey={}", req.getTestKey(), e);
            result = ConfigTestResult.fail("测试执行异常");
        }
        result.setElapsedMs(System.currentTimeMillis() - start);
        return result;
    }
}
