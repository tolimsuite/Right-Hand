package cn.tolim.righthand.application.core.compose.service;

import cn.tolim.righthand.application.core.compose.dto.TencentAsrConfigUpdateCommand;
import cn.tolim.righthand.application.core.compose.dto.TencentAsrTestRequest;
import cn.tolim.righthand.application.core.compose.dto.TencentAsrTestResult;
import java.util.Map;

public interface TencentAsrAdminConfigService {

    Map<String, String> getMaskedConfig();

    void save(TencentAsrConfigUpdateCommand command);

    TencentAsrTestResult test(TencentAsrTestRequest request);
}
