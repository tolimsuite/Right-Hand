package cn.tolim.righthand.application.core.auth.service;

import java.util.Map;

/** Public (anonymous) site configuration used by the web client before sign-in. */
public interface PublicConfigService {
    Map<String, Object> publicConfig();
}
