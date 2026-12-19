package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandImageModerationLog;

public interface IRightHandImageModerationLogService {
    void record(RightHandImageModerationLog log);

    int cleanExpired();
}
