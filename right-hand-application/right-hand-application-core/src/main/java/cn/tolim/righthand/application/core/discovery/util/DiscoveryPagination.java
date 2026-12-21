package cn.tolim.righthand.application.core.discovery.util;

import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class DiscoveryPagination {
    private DiscoveryPagination() {}

    public static int pageNum(Integer value) {
        int resolved = value == null ? 1 : value;
        if (resolved < 1) {
            throw failure(Messages.get("error.application_core.discovery.util.discovery_pagination.1"));
        }
        return resolved;
    }

    public static int pageSize(Integer value, int defaultValue) {
        int resolved = value == null ? defaultValue : value;
        if (resolved < 1 || resolved > 100) {
            throw failure(Messages.get("error.application_core.discovery.util.discovery_pagination.2"));
        }
        return resolved;
    }

    private static ServiceException failure(String message) {
        log.warn(Messages.get("log.application_core.discovery.util.discovery_pagination.1", message));
        return new ServiceException(message);
    }
}
