package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandConfig;
import cn.tolim.righthand.application.core.platform.mapper.RightHandConfigMapper;
import cn.tolim.righthand.communal.integration.core.service.ConfigService;
import cn.tolim.righthand.communal.storage.*;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LocalStorageRootService {
    private final ConfigService configs;
    private final RightHandConfigMapper mapper;
    private final LocalStorageBootstrap runtime;

    public Map<String, Object> detail() {
        Map<String, Object> view = new LinkedHashMap<>();
        String root = value("root"), previous = value("previous_root");
        view.put("configuredRoot", root);
        view.put(
                "activeRoot",
                runtime.activeRoot() == null ? null : runtime.activeRoot().toString());
        view.put("publicRoot", runtime.publicRoot().toString());
        view.put("privateRoot", cn.tolim.righthand.communal.config.RightHandAppConfig.getPrivateProfile());
        view.put("restartRequired", !root.isBlank() && !root.equals(Objects.toString(runtime.activeRoot(), "")));
        view.put("configurationDigest", digest(root + "\n" + previous));
        view.put("migratedFiles", runtime.copiedFiles());
        return view;
    }

    @Transactional(rollbackFor = Exception.class)
    public synchronized Map<String, Object> save(String root, String expectedDigest, String actor) {
        mapper.selectList(new LambdaQueryWrapper<RightHandConfig>()
                .eq(RightHandConfig::getCategory, "local_storage")
                .last("FOR UPDATE"));
        if (!Objects.equals(detail().get("configurationDigest"), expectedDigest))
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.local_storage_root_service.1"), 409);
        try {
            Path target = LocalStorageMigration.validateRoot(root);
            if (target.equals(runtime.activeRoot()))
                throw new ServiceException(
                        Messages.get("error.application_core.platform.service.local_storage_root_service.2"));
            LocalStorageMigration.preflight(target, runtime.sourceRoots());
            put("previous_root", Objects.toString(runtime.activeRoot(), ""), actor);
            put("root", target.toString(), actor);
            return detail();
        } catch (java.io.IOException invalid) {
            throw new ServiceException(invalid.getMessage());
        }
    }

    private String value(String key) {
        return Objects.toString(configs.getConfigValue("local_storage", key), "");
    }

    private void put(String key, String value, String actor) {
        RightHandConfig row = mapper
                .selectList(new LambdaQueryWrapper<RightHandConfig>()
                        .eq(RightHandConfig::getCategory, "local_storage")
                        .eq(RightHandConfig::getConfigName, key)
                        .eq(RightHandConfig::getDelFlag, "0")
                        .orderByDesc(RightHandConfig::getId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        boolean insert = row == null;
        if (insert) {
            row = new RightHandConfig();
            row.setCategory("local_storage");
            row.setConfigName(key);
            row.setDelFlag("0");
            row.setCreateBy(actor);
            row.setCreateTime(new Date());
        }
        row.setConfigValue(value);
        row.setConfigDict("统一本地存储目录；仅专用配置入口维护，重启生效");
        row.setUpdateBy(actor);
        row.setUpdateTime(new Date());
        if (insert) mapper.insert(row);
        else mapper.updateById(row);
    }

    private static String digest(String value) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
