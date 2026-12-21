package cn.tolim.righthand.application.core.agent.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.agent.IRightHandAgentService;
import cn.tolim.righthand.application.core.agent.dto.AgentQueryRequest;
import cn.tolim.righthand.application.core.agent.vo.AgentInfoVO;
import cn.tolim.righthand.application.core.agent.vo.AgentListGroupVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandAgent;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModelFuncConfig;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAgentMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelFuncConfigService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.support.GenerationBindingGuard;
import cn.tolim.righthand.application.core.projectgenconfig.matrix.IGenAgentMatrixResolver;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class RightHandAgentServiceImpl extends ServiceImpl<RightHandAgentMapper, RightHandAgent>
        implements IRightHandAgentService {
    @Autowired
    private GenerationBindingGuard bindingGuard;

    private static final int STATUS_ENABLED = 1;

    private static final String DEL_FLAG_NORMAL = "0";

    private static final String DEL_FLAG_DELETED = "2";

    private static final int STATUS_DISABLED = 0;

    private static final String PROJECT_TYPE_MOVIE = "movie";

    @Lazy
    @Autowired
    private IGenAgentMatrixResolver genAgentMatrixResolver;

    @Lazy
    @Autowired
    private IRightHandComicProjectService rightHandComicProjectService;

    @Lazy
    @Autowired
    private IRightHandComicEpisodeService rightHandComicEpisodeService;

    @Autowired
    private IRightHandAiModelFuncConfigService functionConfigService;

    @Autowired
    private IRightHandAiModelService modelService;

    @Autowired
    private IRightHandAiProviderService providerService;

    @Override
    public RightHandAgent getByAgentCode(String agentCode) {
        if (StrUtil.isBlank(agentCode)) {
            return null;
        }
        LambdaQueryWrapper<RightHandAgent> wrapper = Wrappers.<RightHandAgent>lambdaQuery()
                .eq(RightHandAgent::getAgentCode, agentCode)
                .eq(RightHandAgent::getDelFlag, DEL_FLAG_NORMAL)
                .last("LIMIT 1");
        return this.getOne(wrapper, false);
    }

    @Override
    public RightHandAgent getPromptMetaByAgentCode(String agentCode) {
        if (StrUtil.isBlank(agentCode)) {
            return null;
        }
        LambdaQueryWrapper<RightHandAgent> wrapper = Wrappers.<RightHandAgent>lambdaQuery()
                .select(
                        RightHandAgent::getId,
                        RightHandAgent::getStatus,
                        RightHandAgent::getUpdateTime,
                        RightHandAgent::getCreateTime)
                .eq(RightHandAgent::getAgentCode, agentCode)
                .eq(RightHandAgent::getDelFlag, DEL_FLAG_NORMAL)
                .last("LIMIT 1");
        return this.getOne(wrapper, false);
    }

    @Override
    public RightHandAgent getByAgentCodeAndAssertBizCategory(String agentCode, String expectedBizCategoryCode) {
        if (StrUtil.isBlank(agentCode)) {
            log.error(Messages.get(
                    "log.application_core.agent.impl.right_hand_agent_service_impl.1", expectedBizCategoryCode));
            throw new RuntimeException(
                    Messages.get("error.application_core.agent.impl.right_hand_agent_service_impl.1"));
        }
        RightHandAgent agent = getByAgentCode(agentCode);
        if (Objects.isNull(agent)) {
            log.error(Messages.get("log.application_core.agent.impl.right_hand_agent_service_impl.2", agentCode));
            throw new RuntimeException(
                    Messages.get("error.application_core.agent.impl.right_hand_agent_service_impl.2"));
        }
        if (!Objects.equals(STATUS_ENABLED, agent.getStatus())) {
            log.error(Messages.get(
                    "log.application_core.agent.impl.right_hand_agent_service_impl.3", agentCode, agent.getStatus()));
            throw new RuntimeException(
                    Messages.get("error.application_core.agent.impl.right_hand_agent_service_impl.3"));
        }
        if (!Objects.equals(expectedBizCategoryCode, agent.getBizCategoryCode())) {
            log.error(Messages.get(
                    "log.application_core.agent.impl.right_hand_agent_service_impl.4",
                    agentCode,
                    expectedBizCategoryCode,
                    agent.getBizCategoryCode()));
            throw new RuntimeException(
                    Messages.get("error.application_core.agent.impl.right_hand_agent_service_impl.4"));
        }
        return agent;
    }

    @Override
    public List<RightHandAgent> listAgents(AgentQueryRequest query) {
        LambdaQueryWrapper<RightHandAgent> wrapper =
                Wrappers.<RightHandAgent>lambdaQuery().eq(RightHandAgent::getDelFlag, DEL_FLAG_NORMAL);
        if (Objects.nonNull(query)) {
            if (StrUtil.isNotBlank(query.getBizCategoryCode())) {
                wrapper.eq(RightHandAgent::getBizCategoryCode, query.getBizCategoryCode());
            }
            if (StrUtil.isNotBlank(query.getName())) {
                wrapper.like(RightHandAgent::getName, query.getName());
            }
            if (StrUtil.isNotBlank(query.getAgentCode())) {
                wrapper.eq(RightHandAgent::getAgentCode, query.getAgentCode());
            }
            if (Objects.nonNull(query.getStatus())) {
                wrapper.eq(RightHandAgent::getStatus, query.getStatus());
            }
        }
        wrapper.orderByDesc(RightHandAgent::getId);
        return this.list(wrapper);
    }

    @Override
    public List<AgentListGroupVO> listEnabledAgentsGroupedForClient(List<String> bizCategoryCodes) {
        return listEnabledAgentsGroupedForClient(bizCategoryCodes, null, null, null);
    }

    @Override
    public List<AgentListGroupVO> listEnabledAgentsGroupedForClient(
            List<String> bizCategoryCodes, Long projectId, Long episodeId, Long userId) {
        List<String> distinctCodes = new ArrayList<>();
        if (CollectionUtil.isNotEmpty(bizCategoryCodes)) {
            for (String code : bizCategoryCodes) {
                if (StrUtil.isNotBlank(code) && !distinctCodes.contains(code)) {
                    distinctCodes.add(code);
                }
            }
        }

        LambdaQueryWrapper<RightHandAgent> wrapper = Wrappers.<RightHandAgent>lambdaQuery()
                .select(
                        RightHandAgent::getId,
                        RightHandAgent::getAgentCode,
                        RightHandAgent::getName,
                        RightHandAgent::getIconUrl,
                        RightHandAgent::getSubTitle,
                        RightHandAgent::getIntroduction,
                        RightHandAgent::getModelCode,
                        RightHandAgent::getBizCategoryCode,
                        RightHandAgent::getStatus)
                .eq(RightHandAgent::getDelFlag, DEL_FLAG_NORMAL)
                .eq(RightHandAgent::getStatus, STATUS_ENABLED);
        if (CollectionUtil.isNotEmpty(distinctCodes)) {
            wrapper.in(RightHandAgent::getBizCategoryCode, distinctCodes);
        }
        wrapper.orderByAsc(RightHandAgent::getId);
        List<RightHandAgent> rows = this.list(wrapper);

        List<AgentListGroupVO> result;
        if (CollectionUtil.isNotEmpty(distinctCodes)) {
            Map<String, List<AgentInfoVO>> bucket = new LinkedHashMap<>();
            for (String code : distinctCodes) {
                bucket.put(code, new ArrayList<>());
            }
            if (CollectionUtil.isNotEmpty(rows)) {
                for (RightHandAgent row : rows) {
                    List<AgentInfoVO> list = bucket.get(row.getBizCategoryCode());
                    if (list != null) {
                        list.add(toClientVO(row));
                    }
                }
            }
            result = new ArrayList<>(bucket.size());
            for (Map.Entry<String, List<AgentInfoVO>> entry : bucket.entrySet()) {
                AgentListGroupVO group = new AgentListGroupVO();
                group.setBizCategoryCode(entry.getKey());
                group.setAgents(entry.getValue());
                result.add(group);
            }
        } else if (CollectionUtil.isEmpty(rows)) {
            result = new ArrayList<>();
        } else {
            Map<String, List<AgentInfoVO>> bucket = new LinkedHashMap<>();
            for (RightHandAgent row : rows) {
                String key = StrUtil.isBlank(row.getBizCategoryCode()) ? null : row.getBizCategoryCode();
                bucket.computeIfAbsent(key, k -> new ArrayList<>()).add(toClientVO(row));
            }
            result = new ArrayList<>(bucket.size());
            for (Map.Entry<String, List<AgentInfoVO>> entry : bucket.entrySet()) {
                AgentListGroupVO group = new AgentListGroupVO();
                group.setBizCategoryCode(entry.getKey());
                group.setAgents(entry.getValue());
                result.add(group);
            }
        }

        filterByProjectCreationMode(result, projectId, episodeId, userId);
        return result;
    }

    private void filterByProjectCreationMode(
            List<AgentListGroupVO> groups, Long projectId, Long episodeId, Long userId) {
        if (Objects.isNull(projectId) || CollectionUtil.isEmpty(groups)) {
            return;
        }
        String creationMode = resolveProjectCreationMode(projectId, episodeId, userId);
        if (StrUtil.isBlank(creationMode)) {
            log.info(Messages.get(
                    "log.application_core.agent.impl.right_hand_agent_service_impl.5", projectId, episodeId));
            return;
        }
        List<String> bizCodes = new ArrayList<>();
        for (AgentListGroupVO group : groups) {
            if (StrUtil.isNotBlank(group.getBizCategoryCode())) {
                bizCodes.add(group.getBizCategoryCode());
            }
        }
        Map<String, List<String>> managedPools = genAgentMatrixResolver.listManagedScenePools(bizCodes, creationMode);
        for (AgentListGroupVO group : groups) {
            String biz = group.getBizCategoryCode();
            if (StrUtil.isBlank(biz) || !managedPools.containsKey(biz)) {
                continue;
            }
            List<String> pool = managedPools.get(biz);
            List<AgentInfoVO> kept = new ArrayList<>();
            if (CollectionUtil.isNotEmpty(pool) && CollectionUtil.isNotEmpty(group.getAgents())) {
                Map<String, AgentInfoVO> byCode = new HashMap<>();
                for (AgentInfoVO a : group.getAgents()) {
                    byCode.put(a.getAgentCode(), a);
                }
                for (String code : pool) {
                    AgentInfoVO a = byCode.get(code);
                    if (Objects.nonNull(a)) {
                        kept.add(a);
                    }
                }
            }
            group.setAgents(kept);
        }
    }

    private String resolveProjectCreationMode(Long projectId, Long episodeId, Long userId) {
        RightHandComicProject project =
                rightHandComicProjectService.getOne(Wrappers.<RightHandComicProject>lambdaQuery()
                        .select(
                                RightHandComicProject::getId,
                                RightHandComicProject::getProjectType,
                                RightHandComicProject::getDefaultCreationMode)
                        .eq(RightHandComicProject::getId, projectId)
                        .eq(RightHandComicProject::getUserId, userId)
                        .last("limit 1"));
        if (Objects.isNull(project)) {
            return "";
        }
        if (!Objects.equals(PROJECT_TYPE_MOVIE, project.getProjectType()) && Objects.nonNull(episodeId)) {
            RightHandComicEpisode episode =
                    rightHandComicEpisodeService.getOne(Wrappers.<RightHandComicEpisode>lambdaQuery()
                            .select(RightHandComicEpisode::getId, RightHandComicEpisode::getCreationMode)
                            .eq(RightHandComicEpisode::getId, episodeId)
                            .eq(RightHandComicEpisode::getProjectId, projectId)
                            .eq(RightHandComicEpisode::getUserId, userId)
                            .eq(RightHandComicEpisode::getDelFlag, DEL_FLAG_NORMAL)
                            .last("limit 1"));
            if (Objects.nonNull(episode) && StrUtil.isNotBlank(episode.getCreationMode())) {
                return episode.getCreationMode().trim();
            }
        }
        return StrUtil.trimToEmpty(project.getDefaultCreationMode());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int insertAgent(RightHandAgent agent) {
        bindingGuard.lock(java.util.Collections.singletonList(agent.getModelCode()), List.of());
        String currentUser = currentUserName();
        agent.setCreateBy(currentUser);
        agent.setCreateTime(DateUtils.getNowDate());
        agent.setUpdateBy(currentUser);
        agent.setUpdateTime(DateUtils.getNowDate());
        if (Objects.isNull(agent.getStatus())) {
            agent.setStatus(STATUS_ENABLED);
        }
        if (StrUtil.isBlank(agent.getDelFlag())) {
            agent.setDelFlag(DEL_FLAG_NORMAL);
        }
        validateAgentDefinition(agent, null);
        return this.save(agent) ? 1 : 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int updateAgent(RightHandAgent agent) {
        if (Objects.isNull(agent) || Objects.isNull(agent.getId())) {
            throw new ServiceException(
                    Messages.get("error.application_core.agent.impl.right_hand_agent_service_impl.5"));
        }
        bindingGuard.lock(java.util.Collections.singletonList(agent.getModelCode()), List.of());
        validateAgentDefinition(agent, agent.getId());
        agent.setUpdateBy(currentUserName());
        agent.setUpdateTime(DateUtils.getNowDate());
        return this.updateById(agent) ? 1 : 0;
    }

    @Override
    public int deleteAgentById(Long id) {
        return this.update(Wrappers.<RightHandAgent>lambdaUpdate()
                        .eq(RightHandAgent::getId, id)
                        .eq(RightHandAgent::getDelFlag, DEL_FLAG_NORMAL)
                        .set(RightHandAgent::getStatus, STATUS_DISABLED)
                        .set(RightHandAgent::getDelFlag, DEL_FLAG_DELETED)
                        .set(RightHandAgent::getUpdateBy, currentUserName())
                        .set(RightHandAgent::getUpdateTime, DateUtils.getNowDate()))
                ? 1
                : 0;
    }

    private void validateAgentDefinition(RightHandAgent agent, Long selfId) {
        if (Objects.isNull(agent)) {
            throw new ServiceException(
                    Messages.get("error.application_core.agent.impl.right_hand_agent_service_impl.6"));
        }
        agent.setAgentCode(StrUtil.trim(agent.getAgentCode()));
        agent.setBizCategoryCode(StrUtil.trim(agent.getBizCategoryCode()));
        agent.setModelCode(StrUtil.trimToNull(agent.getModelCode()));
        if (StrUtil.isBlank(agent.getAgentCode()) || StrUtil.isBlank(agent.getBizCategoryCode())) {
            throw new ServiceException(
                    Messages.get("error.application_core.agent.impl.right_hand_agent_service_impl.7"));
        }

        RightHandAgent persisted = null;
        if (Objects.nonNull(selfId)) {
            persisted = this.getOne(
                    Wrappers.<RightHandAgent>lambdaQuery()
                            .select(
                                    RightHandAgent::getId,
                                    RightHandAgent::getAgentCode,
                                    RightHandAgent::getBizCategoryCode)
                            .eq(RightHandAgent::getId, selfId)
                            .eq(RightHandAgent::getDelFlag, DEL_FLAG_NORMAL)
                            .last("limit 1"),
                    false);
            if (Objects.isNull(persisted)) {
                throw new ServiceException(
                        Messages.get("error.application_core.agent.impl.right_hand_agent_service_impl.2"));
            }
            if (!Objects.equals(persisted.getAgentCode(), agent.getAgentCode())) {
                throw new ServiceException(
                        Messages.get("error.application_core.agent.impl.right_hand_agent_service_impl.8"));
            }
            if (!Objects.equals(persisted.getBizCategoryCode(), agent.getBizCategoryCode())) {
                throw new ServiceException(
                        Messages.get("error.application_core.agent.impl.right_hand_agent_service_impl.9"));
            }
        }

        RightHandAgent duplicate = this.getOne(
                Wrappers.<RightHandAgent>lambdaQuery()
                        .select(RightHandAgent::getId)
                        .eq(RightHandAgent::getAgentCode, agent.getAgentCode())
                        .eq(RightHandAgent::getDelFlag, DEL_FLAG_NORMAL)
                        .ne(Objects.nonNull(selfId), RightHandAgent::getId, selfId)
                        .last("limit 1"),
                false);
        if (Objects.nonNull(duplicate)) {
            throw new ServiceException(
                    Messages.get("error.application_core.agent.impl.right_hand_agent_service_impl.10"));
        }

        RightHandAiModelFuncConfig functionConfig = functionConfigService.getOne(
                Wrappers.<RightHandAiModelFuncConfig>lambdaQuery()
                        .select(
                                RightHandAiModelFuncConfig::getId, RightHandAiModelFuncConfig::getFuncCode,
                                RightHandAiModelFuncConfig::getModelIds, RightHandAiModelFuncConfig::getStatus)
                        .eq(RightHandAiModelFuncConfig::getFuncCode, agent.getBizCategoryCode())
                        .eq(RightHandAiModelFuncConfig::getDelFlag, DEL_FLAG_NORMAL)
                        .last("limit 1"),
                false);
        if (Objects.isNull(functionConfig)) {
            throw new ServiceException(
                    Messages.get("error.application_core.agent.impl.right_hand_agent_service_impl.11"));
        }
        if (Objects.equals(STATUS_ENABLED, agent.getStatus()) && !Objects.equals("0", functionConfig.getStatus())) {
            throw new ServiceException(
                    Messages.get("error.application_core.agent.impl.right_hand_agent_service_impl.12"));
        }
        if (StrUtil.isBlank(agent.getModelCode())) {
            return;
        }

        RightHandAiModel model = modelService.getOne(
                Wrappers.<RightHandAiModel>lambdaQuery()
                        .select(
                                RightHandAiModel::getId, RightHandAiModel::getProviderId,
                                RightHandAiModel::getModelCode, RightHandAiModel::getStatus)
                        .eq(RightHandAiModel::getModelCode, agent.getModelCode())
                        .eq(RightHandAiModel::getDelFlag, DEL_FLAG_NORMAL)
                        .last("limit 1"),
                false);
        if (Objects.isNull(model)) {
            throw new ServiceException(
                    Messages.get("error.application_core.agent.impl.right_hand_agent_service_impl.13"));
        }
        List<Long> poolIds;
        try {
            poolIds = JSONUtil.toList(functionConfig.getModelIds(), Long.class);
        } catch (Exception e) {
            throw new ServiceException(
                    Messages.get("error.application_core.agent.impl.right_hand_agent_service_impl.14"));
        }
        if (!poolIds.contains(model.getId())) {
            throw new ServiceException(
                    Messages.get("error.application_core.agent.impl.right_hand_agent_service_impl.15"));
        }
        if (Objects.equals(STATUS_ENABLED, agent.getStatus()) && !Objects.equals("0", model.getStatus())) {
            throw new ServiceException(
                    Messages.get("error.application_core.agent.impl.right_hand_agent_service_impl.16"));
        }
        if (Objects.equals(STATUS_ENABLED, agent.getStatus())) {
            RightHandAiProvider provider = providerService.getOne(
                    Wrappers.<RightHandAiProvider>lambdaQuery()
                            .select(RightHandAiProvider::getId)
                            .eq(RightHandAiProvider::getId, model.getProviderId())
                            .eq(RightHandAiProvider::getStatus, "0")
                            .eq(RightHandAiProvider::getDelFlag, DEL_FLAG_NORMAL)
                            .last("limit 1"),
                    false);
            if (Objects.isNull(provider)) {
                throw new ServiceException(
                        Messages.get("error.application_core.agent.impl.right_hand_agent_service_impl.17"));
            }
        }
    }

    @Override
    public AgentInfoVO toClientVO(RightHandAgent agent) {
        if (Objects.isNull(agent)) {
            return null;
        }
        AgentInfoVO vo = new AgentInfoVO();
        vo.setId(agent.getId());
        vo.setAgentCode(agent.getAgentCode());
        vo.setName(agent.getName());
        vo.setIconUrl(agent.getIconUrl());
        vo.setSubTitle(agent.getSubTitle());
        vo.setIntroduction(agent.getIntroduction());
        vo.setModelCode(agent.getModelCode());
        vo.setBizCategoryCode(agent.getBizCategoryCode());
        vo.setStatus(agent.getStatus());
        return vo;
    }

    private String currentUserName() {
        try {
            String name = SecurityUtils.getUsername();
            return StrUtil.blankToDefault(name, "system");
        } catch (Exception ignore) {
            return "system";
        }
    }
}
