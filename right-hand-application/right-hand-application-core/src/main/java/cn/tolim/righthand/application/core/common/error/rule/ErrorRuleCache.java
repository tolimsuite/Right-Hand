package cn.tolim.righthand.application.core.common.error.rule;

import cn.tolim.righthand.application.core.platform.domain.RightHandProviderErrorRule;
import cn.tolim.righthand.application.core.platform.mapper.RightHandProviderErrorRuleMapper;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ErrorRuleCache {

    private static final String LOCAL_CACHE_DIR = ".right-hand/cache";
    private static final String LOCAL_CACHE_FILE = "error-rules.json";

    @org.springframework.beans.factory.annotation.Value(
            "${right-hand.error-rule-cache.directory:${user.home}/.right-hand/cache}")
    private String cacheDirectory;

    private final RightHandProviderErrorRuleMapper errorRuleMapper;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private volatile Map<String, List<RightHandProviderErrorRule>> bucketed = new HashMap<>();

    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();

    @PostConstruct
    public void init() {
        try {
            rebuild();
            return;
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.common.error.rule.error_rule_cache.1"), e);
        }
        if (loadFromLocalFile()) {
            log.info(Messages.get("log.application_core.common.error.rule.error_rule_cache.2"));
        } else {
            log.error(Messages.get("log.application_core.common.error.rule.error_rule_cache.3"));
        }
    }

    public List<RightHandProviderErrorRule> findEffective(String providerCode, String modelCode) {
        lock.readLock().lock();
        try {
            List<RightHandProviderErrorRule> merged = new ArrayList<>();
            if (StringUtils.isNotBlank(modelCode)) {
                List<RightHandProviderErrorRule> modelRules = bucketed.get("M:" + modelCode);
                if (modelRules != null) {
                    merged.addAll(modelRules);
                }
            }
            if (StringUtils.isNotBlank(providerCode)) {
                List<RightHandProviderErrorRule> providerRules = bucketed.get("P:" + providerCode);
                if (providerRules != null) {
                    merged.addAll(providerRules);
                }
            }
            List<RightHandProviderErrorRule> globalRules = bucketed.get("G");
            if (globalRules != null) {
                merged.addAll(globalRules);
            }
            merged.sort(Comparator.comparingInt(r -> r.getPriority() == null ? Integer.MAX_VALUE : r.getPriority()));
            return merged;
        } finally {
            lock.readLock().unlock();
        }
    }

    public void refresh(String providerCode) {
        rebuild();
    }

    public void rebuild() {
        log.info(Messages.get("log.application_core.common.error.rule.error_rule_cache.4"));
        LambdaQueryWrapper<RightHandProviderErrorRule> qw = new LambdaQueryWrapper<>();
        qw.eq(RightHandProviderErrorRule::getEnabled, 1);
        List<RightHandProviderErrorRule> all = errorRuleMapper.selectList(qw);
        Map<String, List<RightHandProviderErrorRule>> newBuckets = bucket(all);
        lock.writeLock().lock();
        try {
            this.bucketed = newBuckets;
        } finally {
            lock.writeLock().unlock();
        }
        try {
            writeLocalFile(all);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.common.error.rule.error_rule_cache.5", e.getMessage()));
        }
        log.info(Messages.get(
                "log.application_core.common.error.rule.error_rule_cache.6", all.size(), newBuckets.size()));
    }

    private Map<String, List<RightHandProviderErrorRule>> bucket(List<RightHandProviderErrorRule> rules) {
        Map<String, List<RightHandProviderErrorRule>> map = new HashMap<>();
        for (RightHandProviderErrorRule rule : rules) {
            String key = bucketKey(rule);
            map.computeIfAbsent(key, k -> new ArrayList<>()).add(rule);
        }
        for (List<RightHandProviderErrorRule> list : map.values()) {
            list.sort(Comparator.comparingInt(r -> r.getPriority() == null ? Integer.MAX_VALUE : r.getPriority()));
        }
        return map;
    }

    private String bucketKey(RightHandProviderErrorRule rule) {
        if (StringUtils.isNotBlank(rule.getModelCode())) {
            return "M:" + rule.getModelCode();
        }
        if (StringUtils.isNotBlank(rule.getProviderCode())) {
            return "P:" + rule.getProviderCode();
        }
        return "G";
    }

    private boolean loadFromLocalFile() {
        File file = localCacheFile();
        if (!file.exists() || !file.isFile()) {
            log.info(Messages.get("log.application_core.common.error.rule.error_rule_cache.7", file.getAbsolutePath()));
            return false;
        }
        try {
            ErrorRuleCacheSnapshot snapshot = objectMapper.readValue(file, ErrorRuleCacheSnapshot.class);
            if (snapshot == null || !Objects.equals(ErrorRuleCacheSnapshot.CURRENT_VERSION, snapshot.getVersion())) {
                log.warn(Messages.get(
                        "log.application_core.common.error.rule.error_rule_cache.8",
                        ErrorRuleCacheSnapshot.CURRENT_VERSION,
                        snapshot == null ? null : snapshot.getVersion()));
                return false;
            }
            List<RightHandProviderErrorRule> rules = snapshot.getRules() == null
                    ? new ArrayList<>()
                    : snapshot.getRules().stream()
                            .filter(r -> r.getEnabled() != null && r.getEnabled() == 1)
                            .collect(Collectors.toList());
            Map<String, List<RightHandProviderErrorRule>> newBuckets = bucket(rules);
            lock.writeLock().lock();
            try {
                this.bucketed = newBuckets;
            } finally {
                lock.writeLock().unlock();
            }
            log.info(Messages.get("log.application_core.common.error.rule.error_rule_cache.9", rules.size()));
            return true;
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.common.error.rule.error_rule_cache.10", e.getMessage()));
            return false;
        }
    }

    private void writeLocalFile(List<RightHandProviderErrorRule> rules) throws IOException {
        File file = localCacheFile();
        File dir = file.getParentFile();
        if (dir != null && !dir.exists()) {
            Files.createDirectories(dir.toPath());
        }
        ErrorRuleCacheSnapshot snapshot = new ErrorRuleCacheSnapshot();
        snapshot.setVersion(ErrorRuleCacheSnapshot.CURRENT_VERSION);
        snapshot.setExportTime(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()));
        snapshot.setRuleCount(rules.size());
        snapshot.setRules(rules);
        objectMapper.writerWithDefaultPrettyPrinter().writeValue(file, snapshot);
        log.info(Messages.get("log.application_core.common.error.rule.error_rule_cache.11", file.getAbsolutePath()));
    }

    private File localCacheFile() {
        return new File(cacheDirectory, LOCAL_CACHE_FILE);
    }
}
