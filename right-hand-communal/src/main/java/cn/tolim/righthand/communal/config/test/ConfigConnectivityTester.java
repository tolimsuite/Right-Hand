package cn.tolim.righthand.communal.config.test;

public interface ConfigConnectivityTester {

    String testKey();

    ConfigTestResult test(ConfigTestRequest request);
}
