package cn.tolim.righthand.application.core.projectgenconfig.matrix.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenAgentPool;
import cn.tolim.righthand.application.core.platform.service.IRightHandGenAgentPoolService;
import cn.tolim.righthand.application.core.projectgenconfig.matrix.GenAgentMatrixResult;
import cn.tolim.righthand.application.core.projectgenconfig.matrix.IGenAgentMatrixResolver;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class GenAgentMatrixResolverImpl implements IGenAgentMatrixResolver {

    private static final String DEL_FLAG_NORMAL = "0";

    private static final String STATUS_ENABLED = "0";

    private static final String IS_DEFAULT_YES = "1";

    private static final String WILDCARD = "*";

    @Autowired
    private IRightHandGenAgentPoolService rightHandGenAgentPoolService;

    @Override
    public GenAgentMatrixResult resolve(
            String bizCategoryCode, String creationMode, String scriptType, String strategy) {
        List<RightHandGenAgentPool> poolRows = listEnabledRows(bizCategoryCode, creationMode, null);
        if (CollectionUtil.isEmpty(poolRows)) {
            return GenAgentMatrixResult.builder()
                    .bizCategoryCode(bizCategoryCode)
                    .agentPool(new ArrayList<>())
                    .configured(false)
                    .build();
        }
        Set<String> pool = new LinkedHashSet<>();
        for (RightHandGenAgentPool r : poolRows) {
            if (StrUtil.isNotBlank(r.getAgentCode())) {
                pool.add(r.getAgentCode());
            }
        }
        List<RightHandGenAgentPool> defaultRows = listEnabledRows(bizCategoryCode, creationMode, scriptType);
        RightHandGenAgentPool def = defaultRows.stream()
                .filter(r -> Objects.equals(strategy, r.getStrategy()) && IS_DEFAULT_YES.equals(r.getIsDefault()))
                .findFirst()
                .orElseGet(() -> defaultRows.stream()
                        .filter(r -> Objects.equals(strategy, r.getStrategy()))
                        .findFirst()
                        .orElse(null));
        return GenAgentMatrixResult.builder()
                .bizCategoryCode(bizCategoryCode)
                .agentCode(def == null ? null : def.getAgentCode())
                .modelCode(def == null ? null : def.getModelCode())
                .resolution(def == null ? null : def.getResolution())
                .aspectRatio(def == null ? null : def.getAspectRatio())
                .agentPool(new ArrayList<>(pool))
                .configured(true)
                .build();
    }

    @Override
    public List<String> listAgentPool(String bizCategoryCode, String creationMode, String scriptType) {
        List<RightHandGenAgentPool> rows = listEnabledRows(bizCategoryCode, creationMode, null);
        Set<String> pool = new LinkedHashSet<>();
        for (RightHandGenAgentPool r : rows) {
            if (StrUtil.isNotBlank(r.getAgentCode())) {
                pool.add(r.getAgentCode());
            }
        }
        return new ArrayList<>(pool);
    }

    @Override
    public boolean isAgentAllowed(String bizCategoryCode, String creationMode, String scriptType, String agentCode) {
        if (StrUtil.isBlank(agentCode)) {
            return false;
        }
        return listAgentPool(bizCategoryCode, creationMode, scriptType).contains(agentCode.trim());
    }

    @Override
    public boolean isAgentInScenePool(String bizCategoryCode, String agentCode) {
        if (StrUtil.isBlank(bizCategoryCode) || StrUtil.isBlank(agentCode)) {
            return false;
        }
        List<RightHandGenAgentPool> rows =
                rightHandGenAgentPoolService.list(Wrappers.<RightHandGenAgentPool>lambdaQuery()
                        .eq(RightHandGenAgentPool::getBizCategoryCode, bizCategoryCode)
                        .eq(RightHandGenAgentPool::getAgentCode, agentCode.trim())
                        .eq(RightHandGenAgentPool::getStatus, STATUS_ENABLED)
                        .eq(RightHandGenAgentPool::getDelFlag, DEL_FLAG_NORMAL)
                        .last("limit 1"));
        return CollectionUtil.isNotEmpty(rows);
    }

    @Override
    public Map<String, List<String>> listManagedScenePools(Collection<String> bizCategoryCodes, String creationMode) {
        Map<String, List<String>> resultMap = new HashMap<>();
        if (CollectionUtil.isEmpty(bizCategoryCodes)) {
            return resultMap;
        }
        Set<String> bizSet = new LinkedHashSet<>();
        for (String b : bizCategoryCodes) {
            if (StrUtil.isNotBlank(b)) {
                bizSet.add(b.trim());
            }
        }
        if (bizSet.isEmpty()) {
            return resultMap;
        }
        List<RightHandGenAgentPool> rows =
                rightHandGenAgentPoolService.list(Wrappers.<RightHandGenAgentPool>lambdaQuery()
                        .select(
                                RightHandGenAgentPool::getBizCategoryCode,
                                RightHandGenAgentPool::getCreationMode,
                                RightHandGenAgentPool::getAgentCode)
                        .in(RightHandGenAgentPool::getBizCategoryCode, bizSet)
                        .eq(RightHandGenAgentPool::getStatus, STATUS_ENABLED)
                        .eq(RightHandGenAgentPool::getDelFlag, DEL_FLAG_NORMAL)
                        .orderByAsc(RightHandGenAgentPool::getSortOrder)
                        .orderByAsc(RightHandGenAgentPool::getId));
        String cm = StrUtil.trimToEmpty(creationMode);
        Map<String, LinkedHashSet<String>> tmp = new LinkedHashMap<>();
        for (RightHandGenAgentPool r : rows) {
            String biz = r.getBizCategoryCode();
            LinkedHashSet<String> pool = tmp.computeIfAbsent(biz, k -> new LinkedHashSet<>());
            if (StrUtil.isNotBlank(r.getAgentCode())
                    && (Objects.equals(cm, r.getCreationMode()) || WILDCARD.equals(r.getCreationMode()))) {
                pool.add(r.getAgentCode());
            }
        }
        for (Map.Entry<String, LinkedHashSet<String>> e : tmp.entrySet()) {
            resultMap.put(e.getKey(), new ArrayList<>(e.getValue()));
        }
        return resultMap;
    }

    private List<RightHandGenAgentPool> listEnabledRows(
            String bizCategoryCode, String creationMode, String scriptType) {
        if (StrUtil.isBlank(bizCategoryCode)) {
            return new ArrayList<>();
        }
        boolean filterScriptType = StrUtil.isNotBlank(scriptType);
        LambdaQueryWrapper<RightHandGenAgentPool> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandGenAgentPool::getBizCategoryCode, bizCategoryCode)
                .in(RightHandGenAgentPool::getCreationMode, candidates(creationMode))
                .in(filterScriptType, RightHandGenAgentPool::getScriptType, candidates(scriptType))
                .eq(RightHandGenAgentPool::getStatus, STATUS_ENABLED)
                .eq(RightHandGenAgentPool::getDelFlag, DEL_FLAG_NORMAL)
                .orderByAsc(RightHandGenAgentPool::getSortOrder)
                .orderByAsc(RightHandGenAgentPool::getId);
        return rightHandGenAgentPoolService.list(wrapper);
    }

    private List<String> candidates(String value) {
        if (StrUtil.isBlank(value)) {
            return java.util.Collections.singletonList(WILDCARD);
        }
        return java.util.Arrays.asList(value.trim(), WILDCARD);
    }
}
