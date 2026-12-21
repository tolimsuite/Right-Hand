package cn.tolim.righthand.application.core.skill.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.businessgroup.service.BusinessGroupService;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.service.support.ModelReferenceGuard;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkill;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillDraft;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillRelation;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillResource;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillVersion;
import cn.tolim.righthand.application.core.skill.dto.SkillPackageAdminRequests;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillDraftMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillRelationMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillResourceMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillVersionMapper;
import cn.tolim.righthand.application.core.skill.service.ISkillPackageAdminService;
import cn.tolim.righthand.application.core.skill.service.PackageDocumentReferences;
import cn.tolim.righthand.application.core.skill.service.SkillCoverPolicy;
import cn.tolim.righthand.application.core.skill.service.SkillModelConfiguration;
import cn.tolim.righthand.application.core.skill.service.SkillModelService;
import cn.tolim.righthand.application.core.skill.service.SkillPackageDigestCalculator;
import cn.tolim.righthand.application.core.skill.service.SkillPackageResourceLoader;
import cn.tolim.righthand.application.core.skill.service.SkillRuntimeCapabilities;
import cn.tolim.righthand.application.core.skill.vo.SkillAdminVO;
import cn.tolim.righthand.application.core.skill.vo.SkillPackageAdminVO;
import cn.tolim.righthand.core.service.ISysConfigService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import jakarta.validation.groups.Default;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
@Slf4j
public class SkillPackageAdminServiceImpl implements ISkillPackageAdminService {
    private static final String NORMAL = "0";
    private static final String DELETED = "1";
    private static final String ENABLED = "0";
    private static final String DISABLED = "1";
    private static final String EDITING = "EDITING";
    private static final String DISCARDED = "DISCARDED";
    private static final String PUBLISHED = "PUBLISHED";
    private static final long MAX_SINGLE_RESOURCE_BYTES = 100L * 1024L;
    private static final long MAX_RESOURCE_BYTES = 512L * 1024L;
    private static final Set<String> RESOURCE_TYPES = Set.of("REFERENCE", "INSTRUCTION");
    private static final Set<String> MIME_TYPES = Set.of("text/markdown", "text/plain");
    private static final String SKILL_DOCUMENT_KEY = "__skill_md";
    private static final String PUBLICATION_CONFIG_KEY = "right-hand.skill.allowUserPublicSkills";

    private final RightHandSkillMapper skillMapper;
    private final RightHandSkillDraftMapper draftMapper;
    private final RightHandSkillVersionMapper versionMapper;
    private final RightHandSkillResourceMapper resourceMapper;
    private final RightHandSkillRelationMapper relationMapper;
    private final SkillModelService skillModelService;
    private final ModelReferenceGuard modelReferenceGuard;
    private final SkillPackageResourceLoader packageResourceLoader;
    private final BusinessGroupService businessGroupService;
    private final TransactionTemplate transactionTemplate;
    private final ISysConfigService sysConfigService;
    private final SkillCoverPolicy skillCoverPolicy;

    private final Validator validator;

    @Override
    public SkillPackageAdminVO.DraftDetail copyVersionToNewSkill(
            Long skillId, Long templateVersionId, Long operatorId, String operatorName) {
        RightHandSkill target = requireSkill(skillId);
        if (!"PLATFORM".equals(target.getOwnerType())
                || target.getOwnerUserId() != null
                || !"PRIVATE".equals(target.getVisibility())
                || !DISABLED.equals(target.getStatus())
                || target.getCurrentVersionId() != null
                || versionMapper.selectCount(Wrappers.<RightHandSkillVersion>lambdaQuery()
                                .eq(RightHandSkillVersion::getSkillId, target.getId()))
                        != 0L) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.1"));
        }
        RightHandSkillVersion source = requireVersion(templateVersionId);
        RightHandSkill sourceIdentity = requireSkill(source.getSkillId());
        boolean platformSource = "PLATFORM".equals(sourceIdentity.getOwnerType());
        boolean publicUserSource =
                "USER".equals(sourceIdentity.getOwnerType()) && "PUBLIC".equals(sourceIdentity.getVisibility());
        if ((!platformSource && !publicUserSource)
                || !("PUBLIC".equals(sourceIdentity.getVisibility())
                        || "PRIVATE".equals(sourceIdentity.getVisibility()))) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.2"));
        }
        boolean publicFormalVersion =
                "PUBLIC".equals(source.getVisibility()) && PUBLISHED.equals(source.getPublishStatus());
        boolean privateFormalVersion =
                "PRIVATE".equals(source.getVisibility()) && "PRIVATE".equals(source.getPublishStatus());
        boolean validPublicationPair = publicUserSource
                ? publicFormalVersion || privateFormalVersion
                : Objects.equals(source.getVisibility(), sourceIdentity.getVisibility())
                        && (publicFormalVersion || privateFormalVersion);
        if (!Objects.equals(sourceIdentity.getCurrentVersionId(), source.getId())
                || !Objects.equals(source.getSkillId(), sourceIdentity.getId())
                || !Objects.equals(source.getInvocationScope(), sourceIdentity.getInvocationScope())
                || !NORMAL.equals(sourceIdentity.getStatus())
                || !validPublicationPair
                || !NORMAL.equals(source.getStatus())
                || !NORMAL.equals(source.getDelFlag())
                || source.getPackageDigest() == null
                || !source.getPackageDigest().matches("[0-9a-f]{64}")) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.3"));
        }
        packageResourceLoader.verifyVersion(sourceIdentity.getSkillCode(), source);
        if (StrUtil.isBlank(packageResourceLoader.readPublishedSkillMarkdown(sourceIdentity.getSkillCode(), source))) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.4"));
        }
        DraftDocument seed = seedDocument(sourceIdentity, source);
        SkillPackageAdminRequests.DraftSaveRequest copy = new SkillPackageAdminRequests.DraftSaveRequest();
        copy.setSkillId(target.getId());
        copy.setBaseVersionId(null);
        copyPayload(seed, copy);
        return saveDraft(copy, operatorId, operatorName);
    }

    @Override
    public SkillPackageAdminVO.VersionPageResult listVersions(SkillPackageAdminRequests.VersionPageRequest request) {
        RightHandSkill skill = requireSkillLight(request.getSkillId());
        Page<RightHandSkillVersion> page = versionMapper.selectPage(
                new Page<>(request.getPageNum(), request.getPageSize()),
                Wrappers.<RightHandSkillVersion>lambdaQuery()
                        .select(
                                RightHandSkillVersion::getId, RightHandSkillVersion::getSkillId,
                                RightHandSkillVersion::getVersionCode, RightHandSkillVersion::getPublishStatus,
                                RightHandSkillVersion::getPackageDigest, RightHandSkillVersion::getStatus,
                                RightHandSkillVersion::getCreateBy, RightHandSkillVersion::getCreateTime)
                        .eq(RightHandSkillVersion::getSkillId, request.getSkillId())
                        .eq(RightHandSkillVersion::getDelFlag, NORMAL)
                        .orderByDesc(RightHandSkillVersion::getId));
        List<SkillPackageAdminVO.VersionSummary> data = page.getRecords().stream()
                .map(version -> toSummary(version, skill.getCurrentVersionId()))
                .toList();
        return new SkillPackageAdminVO.VersionPageResult(page.getTotal(), data, skill.getCurrentVersionId());
    }

    @Override
    public SkillPackageAdminVO.VersionDetail getVersion(Long versionId) {
        RightHandSkillVersion version = requireVersion(versionId);
        RightHandSkill skill = requireSkillLight(version.getSkillId());
        String skillMarkdown =
                packageResourceLoader.readVerifiedDraftUpgradeSkillMarkdown(skill.getSkillCode(), version);
        return toVersionDetail(skill, version, skillMarkdown);
    }

    @Override
    public void assertIdentityScopeCompatible(Long skillId, String invocationScope, boolean allowDisabledMismatch) {
        RightHandSkill skill = requireSkill(skillId);
        if (skill.getCurrentVersionId() == null) return;
        RightHandSkillVersion version = requireCurrentVersion(skill);
        if (!allowDisabledMismatch && !Objects.equals(invocationScope, version.getInvocationScope())) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.5"));
        }
    }

    @Override
    public void assertCurrentVersionPublishable(Long skillId) {
        RightHandSkill skill = requireSkill(skillId);
        requireCurrentVersionPublishable(skill);
    }

    @Override
    public void assertCurrentVersionRunnable(Long skillId, String targetVisibility) {
        RightHandSkill skill = requireSkill(skillId);
        RightHandSkillVersion version = requireCurrentVersionPublishable(skill);
        if ("PLATFORM".equals(skill.getOwnerType())
                && "PUBLIC".equals(targetVisibility)
                && (!"PUBLIC".equals(version.getVisibility()) || !PUBLISHED.equals(version.getPublishStatus()))) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.6"));
        }
    }

    private RightHandSkillVersion requireCurrentVersionPublishable(RightHandSkill skill) {
        RightHandSkillVersion version = requireCurrentVersion(skill);
        if (!ENABLED.equals(version.getStatus())
                || !NORMAL.equals(version.getDelFlag())
                || !Set.of("PRIVATE", PUBLISHED).contains(version.getPublishStatus())) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.7"));
        }
        if (!Objects.equals(skill.getInvocationScope(), version.getInvocationScope())) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.8"));
        }
        SkillModelConfiguration configuredModels = SkillModelConfiguration.from(version);
        List<Long> modelIds = skillModelService
                .activeModels(configuredModels.selectableModelCodes(), SkillModelService.outputKind(version))
                .values()
                .stream()
                .map(RightHandAiModel::getId)
                .toList();
        List<Long> sortedModelIds = modelIds.stream().sorted().toList();
        for (int offset = 0; offset < sortedModelIds.size(); offset += 100) {
            modelReferenceGuard.lockModels(
                    sortedModelIds.subList(offset, Math.min(offset + 100, sortedModelIds.size())));
        }
        if (!configuredModels.isValid()
                || skillModelService
                                .activeModels(
                                        configuredModels.selectableModelCodes(), SkillModelService.outputKind(version))
                                .size()
                        != configuredModels.selectableModelCodes().size()) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.9"));
        }
        requireRelationsAvailable(skill, version);
        requirePublicRelationsAvailable(version);
        businessGroupService.assertSkillSchemaCompatible(
                skill.getId(), version.getInputSchemaJson(), version.getOutputSchemaJson());
        packageResourceLoader.verifyVersion(skill.getSkillCode(), version);
        if (StrUtil.isBlank(packageResourceLoader.readPublishedSkillMarkdown(skill.getSkillCode(), version))) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.10"));
        }
        return version;
    }

    private void requirePublicRelationsAvailable(RightHandSkillVersion parentVersion) {
        List<RightHandSkillRelation> relations =
                relationMapper.selectList(Wrappers.<RightHandSkillRelation>lambdaQuery()
                        .select(
                                RightHandSkillRelation::getChildSkillId,
                                RightHandSkillRelation::getChildVersionId,
                                RightHandSkillRelation::getRelationKey)
                        .eq(RightHandSkillRelation::getParentVersionId, parentVersion.getId())
                        .eq(RightHandSkillRelation::getDelFlag, NORMAL));
        Set<Long> childIds = relations.stream()
                .map(RightHandSkillRelation::getChildSkillId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<Long> childVersionIds = relations.stream()
                .map(RightHandSkillRelation::getChildVersionId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, RightHandSkill> children = childIds.isEmpty()
                ? Map.of()
                : skillMapper
                        .selectList(Wrappers.<RightHandSkill>lambdaQuery()
                                .select(
                                        RightHandSkill::getId,
                                        RightHandSkill::getOwnerType,
                                        RightHandSkill::getVisibility,
                                        RightHandSkill::getStatus,
                                        RightHandSkill::getDelFlag)
                                .in(RightHandSkill::getId, childIds))
                        .stream()
                        .collect(Collectors.toMap(RightHandSkill::getId, Function.identity()));
        Map<Long, RightHandSkillVersion> childVersions = childVersionIds.isEmpty()
                ? Map.of()
                : versionMapper
                        .selectList(Wrappers.<RightHandSkillVersion>lambdaQuery()
                                .select(
                                        RightHandSkillVersion::getId, RightHandSkillVersion::getSkillId,
                                        RightHandSkillVersion::getVisibility, RightHandSkillVersion::getPublishStatus,
                                        RightHandSkillVersion::getStatus, RightHandSkillVersion::getDelFlag)
                                .in(RightHandSkillVersion::getId, childVersionIds))
                        .stream()
                        .collect(Collectors.toMap(RightHandSkillVersion::getId, Function.identity()));
        for (RightHandSkillRelation relation : relations) {
            RightHandSkill child = children.get(relation.getChildSkillId());
            RightHandSkillVersion childVersion = childVersions.get(relation.getChildVersionId());
            if (child == null
                    || !"PUBLIC".equals(child.getVisibility())
                    || !Set.of("PLATFORM", "USER").contains(child.getOwnerType())
                    || !ENABLED.equals(child.getStatus())
                    || !NORMAL.equals(child.getDelFlag())
                    || childVersion == null
                    || !Objects.equals(childVersion.getSkillId(), child.getId())
                    || !ENABLED.equals(childVersion.getStatus())
                    || !NORMAL.equals(childVersion.getDelFlag())
                    || !Set.of("PRIVATE", "PUBLIC").contains(childVersion.getVisibility())
                    || !Set.of("PRIVATE", PUBLISHED).contains(childVersion.getPublishStatus())
                    || ("PLATFORM".equals(child.getOwnerType())
                            && (!"PUBLIC".equals(childVersion.getVisibility())
                                    || !PUBLISHED.equals(childVersion.getPublishStatus())))) {
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.11"));
            }
        }
    }

    @Override
    public SkillAdminVO.PageResult<SkillPackageAdminVO.DependencySkillOption> listDependencyOptions(
            SkillPackageAdminRequests.DependencySkillPageRequest request) {
        requireSkillLight(request.getSkillId());
        Page<RightHandSkill> page = skillMapper.selectPage(
                new Page<>(request.getPageNum(), request.getPageSize()),
                Wrappers.<RightHandSkill>lambdaQuery()
                        .select(
                                RightHandSkill::getId,
                                RightHandSkill::getSkillCode,
                                RightHandSkill::getName,
                                RightHandSkill::getCurrentVersionId)
                        .ne(RightHandSkill::getId, request.getSkillId())
                        .ne(RightHandSkill::getSkillCode, SkillRuntimeCapabilities.RETIRED_SCREENPLAY_CHAT)
                        .eq(RightHandSkill::getInvocationScope, "INTERNAL")
                        .eq(RightHandSkill::getStatus, ENABLED)
                        .eq(RightHandSkill::getDelFlag, NORMAL)
                        .and(
                                StrUtil.isNotBlank(request.getKeyword()),
                                query -> query.like(RightHandSkill::getSkillCode, StrUtil.trim(request.getKeyword()))
                                        .or()
                                        .like(RightHandSkill::getName, StrUtil.trim(request.getKeyword())))
                        .orderByAsc(RightHandSkill::getSkillCode));
        List<SkillPackageAdminVO.DependencySkillOption> data = page.getRecords().stream()
                .map(child -> {
                    SkillPackageAdminVO.DependencySkillOption option = new SkillPackageAdminVO.DependencySkillOption();
                    option.setSkillId(child.getId());
                    option.setSkillCode(child.getSkillCode());
                    option.setName(SkillRuntimeCapabilities.displayName(child.getSkillCode(), child.getName()));
                    option.setCurrentVersionId(child.getCurrentVersionId());
                    return option;
                })
                .toList();
        return new SkillAdminVO.PageResult<>(page.getTotal(), data);
    }

    @Override
    public SkillAdminVO.PageResult<SkillPackageAdminVO.DependencyVersionOption> listDependencyVersionOptions(
            SkillPackageAdminRequests.DependencyVersionPageRequest request) {
        requireSkillLight(request.getParentSkillId());
        RightHandSkill child = requireSkillLight(request.getChildSkillId());
        if (Objects.equals(request.getParentSkillId(), child.getId())
                || !"INTERNAL".equals(child.getInvocationScope())
                || !ENABLED.equals(child.getStatus())) {
            log.warn(Messages.get(
                    "log.application_core.skill.service.impl.skill_package_admin_service_impl.1",
                    request.getParentSkillId(),
                    request.getChildSkillId()));
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_invocation_service_impl.44"));
        }
        Page<RightHandSkillVersion> page = versionMapper.selectPage(
                new Page<>(request.getPageNum(), request.getPageSize()),
                Wrappers.<RightHandSkillVersion>lambdaQuery()
                        .select(RightHandSkillVersion::getId, RightHandSkillVersion::getVersionCode)
                        .eq(RightHandSkillVersion::getSkillId, child.getId())
                        .eq(RightHandSkillVersion::getInvocationScope, "INTERNAL")
                        .eq(RightHandSkillVersion::getStatus, ENABLED)
                        .eq(RightHandSkillVersion::getDelFlag, NORMAL)
                        .like(
                                StrUtil.isNotBlank(request.getKeyword()),
                                RightHandSkillVersion::getVersionCode,
                                StrUtil.trim(request.getKeyword()))
                        .orderByDesc(RightHandSkillVersion::getId));
        List<SkillPackageAdminVO.DependencyVersionOption> data = page.getRecords().stream()
                .map(version -> {
                    SkillPackageAdminVO.DependencyVersionOption option =
                            new SkillPackageAdminVO.DependencyVersionOption();
                    option.setId(version.getId());
                    option.setVersionCode(version.getVersionCode());
                    option.setCurrent(Objects.equals(child.getCurrentVersionId(), version.getId()));
                    return option;
                })
                .toList();
        return new SkillAdminVO.PageResult<>(page.getTotal(), data);
    }

    @Override
    public List<SkillPackageAdminVO.DependencyLabel> listDependencyLabels(
            SkillPackageAdminRequests.DependencyLabelRequest request) {
        requireSkillLight(request.getParentSkillId());
        Set<Long> requestedVersionIds = new LinkedHashSet<>(request.getVersionIds());
        if (requestedVersionIds.size() > 16) {
            log.warn(Messages.get(
                    "log.application_core.skill.service.impl.skill_package_admin_service_impl.2",
                    request.getParentSkillId(),
                    requestedVersionIds.size()));
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.12"));
        }
        Map<Long, RightHandSkillVersion> versions = versionMapper
                .selectList(Wrappers.<RightHandSkillVersion>lambdaQuery()
                        .select(
                                RightHandSkillVersion::getId,
                                RightHandSkillVersion::getSkillId,
                                RightHandSkillVersion::getVersionCode)
                        .in(RightHandSkillVersion::getId, requestedVersionIds))
                .stream()
                .collect(Collectors.toMap(RightHandSkillVersion::getId, Function.identity()));
        Set<Long> childSkillIds = versions.values().stream()
                .map(RightHandSkillVersion::getSkillId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, RightHandSkill> children = childSkillIds.isEmpty()
                ? Map.of()
                : skillMapper
                        .selectList(Wrappers.<RightHandSkill>lambdaQuery()
                                .select(
                                        RightHandSkill::getId,
                                        RightHandSkill::getSkillCode,
                                        RightHandSkill::getName,
                                        RightHandSkill::getCurrentVersionId)
                                .in(RightHandSkill::getId, childSkillIds)
                                .ne(RightHandSkill::getSkillCode, SkillRuntimeCapabilities.RETIRED_SCREENPLAY_CHAT)
                                .eq(RightHandSkill::getDelFlag, NORMAL))
                        .stream()
                        .collect(Collectors.toMap(RightHandSkill::getId, Function.identity()));
        return requestedVersionIds.stream()
                .map(versionId -> {
                    RightHandSkillVersion version = versions.get(versionId);
                    RightHandSkill child = version == null ? null : children.get(version.getSkillId());
                    if (version == null || child == null) {
                        return null;
                    }
                    SkillPackageAdminVO.DependencyLabel label = new SkillPackageAdminVO.DependencyLabel();
                    label.setChildSkillId(child.getId());
                    label.setChildSkillCode(child.getSkillCode());
                    label.setChildSkillName(
                            SkillRuntimeCapabilities.displayName(child.getSkillCode(), child.getName()));
                    label.setChildVersionId(version.getId());
                    label.setChildVersionCode(version.getVersionCode());
                    label.setCurrent(Objects.equals(child.getCurrentVersionId(), version.getId()));
                    return label;
                })
                .filter(Objects::nonNull)
                .toList();
    }

    @Override
    public SkillPackageAdminVO.DraftDetail getDraft(Long skillId, Long baseVersionId, Long operatorId) {
        try {
            RightHandSkill skill = requireSkill(skillId);
            RightHandSkillDraft draft = draftMapper
                    .selectList(Wrappers.<RightHandSkillDraft>lambdaQuery()
                            .eq(RightHandSkillDraft::getSkillId, skillId)
                            .eq(RightHandSkillDraft::getOwnerUserId, operatorId)
                            .eq(RightHandSkillDraft::getStatus, EDITING)
                            .orderByDesc(RightHandSkillDraft::getId)
                            .last("limit 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (draft != null) {
                return toDraftDetail(skill, draft, parseDraft(draft));
            }
            if (baseVersionId == null && skill.getCurrentVersionId() == null) {
                return toDraftDetail(skill, null, seedIdentityDocument(skill));
            }
            RightHandSkillVersion base =
                    baseVersionId == null ? requireCurrentVersion(skill) : requireVersion(baseVersionId);
            if (!Objects.equals(base.getSkillId(), skill.getId())) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.impl.skill_package_admin_service_impl.3",
                        skillId,
                        baseVersionId));
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.13"));
            }
            DraftDocument document = seedDocument(skill, base);
            return toDraftDetail(skill, null, document);
        } catch (ServiceException error) {
            throw error;
        } catch (RuntimeException error) {
            log.error(
                    Messages.get(
                            "log.application_core.skill.service.impl.skill_package_admin_service_impl.4",
                            skillId,
                            baseVersionId,
                            operatorId),
                    error);
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.14"));
        }
    }

    @Override
    public SkillPackageAdminVO.DraftDetail saveDraft(
            SkillPackageAdminRequests.DraftSaveRequest request, Long operatorId, String operatorName) {
        requireDraftShape(request);
        RightHandSkill skill = requireSkill(request.getSkillId());
        if (!baseVersionValid(skill, request.getBaseVersionId())) {
            log.warn(Messages.get(
                    "log.application_core.skill.service.impl.skill_package_admin_service_impl.3",
                    skill.getId(),
                    request.getBaseVersionId()));
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.13"));
        }
        DraftDocument incoming = document(request, request.getBaseVersionId());
        if (cn.tolim.righthand.application.core.skill.service.StyleAnalysisService.SKILL_CODE.equals(
                skill.getSkillCode())) {
            incoming.setInputSchemaJson(skill.getInputSchemaJson());
            incoming.setOutputSchemaJson(skill.getOutputSchemaJson());
            JSONObject definition = JSON.parseObject(incoming.getDefinitionJson());
            if (definition == null) definition = new JSONObject();
            definition.put("stream", false);
            definition.put("structuredOutputEnabled", true);
            incoming.setDefinitionJson(definition.toJSONString());
        }
        normalizeModelConfiguration(incoming);
        String incomingJson = canonicalDraftJson(incoming);
        String incomingDigest = SecureUtil.sha256(incomingJson);
        String operator = operator(operatorId, operatorName);
        RightHandSkillDraft saved = transactionTemplate.execute(status -> {
            Date now = new Date();
            if (request.getDraftId() == null) {
                RightHandSkillDraft existing = draftMapper
                        .selectList(Wrappers.<RightHandSkillDraft>lambdaQuery()
                                .eq(RightHandSkillDraft::getSkillId, skill.getId())
                                .eq(RightHandSkillDraft::getOwnerUserId, operatorId)
                                .eq(RightHandSkillDraft::getStatus, EDITING)
                                .last("limit 1 for update"))
                        .stream()
                        .findFirst()
                        .orElse(null);
                if (existing != null) {
                    if (Objects.equals(existing.getDraftDigest(), incomingDigest)) {
                        return existing;
                    }
                    log.warn(Messages.get(
                            "log.application_core.skill.service.impl.skill_package_admin_service_impl.5",
                            skill.getId(),
                            operatorId));
                    throw new ServiceException(Messages.get(
                            "error.application_core.skill.service.impl.skill_package_admin_service_impl.15"));
                }
                RightHandSkillDraft created = new RightHandSkillDraft();
                created.setSkillId(skill.getId());
                created.setOwnerUserId(operatorId);
                created.setActiveKey(activeDraftKey(operatorId, skill.getId()));
                created.setDraftJson(incomingJson);
                created.setDraftDigest(incomingDigest);
                created.setStatus(EDITING);
                created.setCreateBy(operator);
                created.setCreateTime(now);
                created.setUpdateBy(operator);
                created.setUpdateTime(now);
                try {
                    if (draftMapper.insert(created) != 1) {
                        log.error(Messages.get(
                                "log.application_core.skill.service.impl.skill_package_admin_service_impl.6",
                                skill.getId(),
                                operatorId));
                        throw new ServiceException(Messages.get(
                                "error.application_core.canvas.service.impl.canvas_project_service_impl.60"));
                    }
                    packageResourceLoader.refreshAfterCommit(skill.getId(), null);
                } catch (DuplicateKeyException error) {
                    RightHandSkillDraft winner = draftMapper
                            .selectList(Wrappers.<RightHandSkillDraft>lambdaQuery()
                                    .eq(RightHandSkillDraft::getSkillId, skill.getId())
                                    .eq(RightHandSkillDraft::getOwnerUserId, operatorId)
                                    .eq(RightHandSkillDraft::getStatus, EDITING)
                                    .last("limit 1 for update"))
                            .stream()
                            .findFirst()
                            .orElse(null);
                    if (winner != null && Objects.equals(winner.getDraftDigest(), incomingDigest)) {
                        return winner;
                    }
                    log.warn(Messages.get(
                            "log.application_core.skill.service.impl.skill_package_admin_service_impl.7",
                            skill.getId(),
                            operatorId));
                    throw new ServiceException(Messages.get(
                            "error.application_core.skill.service.impl.skill_package_admin_service_impl.15"));
                }
                return created;
            }
            RightHandSkillDraft current = draftMapper
                    .selectList(Wrappers.<RightHandSkillDraft>lambdaQuery()
                            .eq(RightHandSkillDraft::getId, request.getDraftId())
                            .eq(RightHandSkillDraft::getSkillId, skill.getId())
                            .eq(RightHandSkillDraft::getOwnerUserId, operatorId)
                            .eq(RightHandSkillDraft::getStatus, EDITING)
                            .last("limit 1 for update"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (current == null) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.impl.skill_package_admin_service_impl.8",
                        request.getDraftId(),
                        operatorId));
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.16"));
            }
            if (Objects.equals(current.getDraftDigest(), incomingDigest)) {
                return current;
            }
            if (!Objects.equals(current.getDraftDigest(), request.getDraftDigest())) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.impl.skill_package_admin_service_impl.9",
                        request.getDraftId(),
                        operatorId));
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.17"));
            }
            current.setDraftJson(incomingJson);
            current.setDraftDigest(incomingDigest);
            current.setUpdateBy(operator);
            current.setUpdateTime(now);
            int changed = draftMapper.update(
                    current,
                    Wrappers.<RightHandSkillDraft>lambdaUpdate()
                            .eq(RightHandSkillDraft::getId, current.getId())
                            .eq(RightHandSkillDraft::getDraftDigest, request.getDraftDigest())
                            .eq(RightHandSkillDraft::getStatus, EDITING));
            if (changed != 1) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.impl.skill_package_admin_service_impl.10",
                        request.getDraftId(),
                        operatorId));
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.17"));
            }
            packageResourceLoader.refreshAfterCommit(skill.getId(), null);
            return current;
        });
        return toDraftDetail(skill, saved, incoming);
    }

    @Override
    public SkillPackageAdminVO.ValidationResult validateDraft(SkillPackageAdminRequests.PackagePayload request) {
        return validatePackage(request, null);
    }

    @Override
    public void discard(SkillPackageAdminRequests.DraftDiscardRequest request, Long operatorId, String operatorName) {
        transactionTemplate.executeWithoutResult(status -> {
            RightHandSkillDraft draft = draftMapper
                    .selectList(Wrappers.<RightHandSkillDraft>lambdaQuery()
                            .eq(RightHandSkillDraft::getId, request.getDraftId())
                            .eq(RightHandSkillDraft::getOwnerUserId, operatorId)
                            .last("limit 1 for update"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (draft == null) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.impl.skill_package_admin_service_impl.11",
                        request.getDraftId(),
                        operatorId));
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.16"));
            }
            if (DISCARDED.equals(draft.getStatus())) {
                try {
                    if (Objects.equals(
                            JSON.parseObject(draft.getDraftJson()).getString("sourceDraftDigest"),
                            request.getDraftDigest())) {
                        return;
                    }
                } catch (RuntimeException error) {
                    log.error(
                            Messages.get(
                                    "log.application_core.skill.service.impl.skill_package_admin_service_impl.12",
                                    draft.getId()),
                            error);
                    throw new ServiceException(Messages.get(
                            "error.application_core.skill.service.impl.skill_package_admin_service_impl.18"));
                }
                log.warn(Messages.get(
                        "log.application_core.skill.service.impl.skill_package_admin_service_impl.13", draft.getId()));
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.19"));
            }
            if (!EDITING.equals(draft.getStatus())) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.impl.skill_package_admin_service_impl.14",
                        draft.getId(),
                        draft.getStatus()));
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.20"));
            }
            if (!Objects.equals(draft.getDraftDigest(), request.getDraftDigest())) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.impl.skill_package_admin_service_impl.15",
                        request.getDraftId(),
                        operatorId));
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.17"));
            }
            Date now = new Date();
            String receiptJson =
                    JSON.toJSONString(Map.of("discarded", true, "sourceDraftDigest", request.getDraftDigest()));
            RightHandSkillDraft update = new RightHandSkillDraft();
            update.setId(draft.getId());
            update.setDraftJson(receiptJson);
            update.setDraftDigest(SecureUtil.sha256(receiptJson));
            update.setStatus(DISCARDED);
            update.setUpdateBy(operator(operatorId, operatorName));
            update.setUpdateTime(now);
            int changed = draftMapper.update(
                    update,
                    Wrappers.<RightHandSkillDraft>lambdaUpdate()
                            .set(RightHandSkillDraft::getActiveKey, null)
                            .eq(RightHandSkillDraft::getId, draft.getId())
                            .eq(RightHandSkillDraft::getDraftDigest, request.getDraftDigest())
                            .eq(RightHandSkillDraft::getStatus, EDITING));
            if (changed != 1) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.impl.skill_package_admin_service_impl.16", draft.getId()));
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.17"));
            }
        });
    }

    @Override
    public SkillPackageAdminVO.VersionDetail publish(
            SkillPackageAdminRequests.DraftPublishRequest request, Long operatorId, String operatorName) {
        PublishedCoordinate coordinate = transactionTemplate.execute(status -> {
            RightHandSkillDraft draft = draftMapper
                    .selectList(Wrappers.<RightHandSkillDraft>lambdaQuery()
                            .eq(RightHandSkillDraft::getId, request.getDraftId())
                            .eq(RightHandSkillDraft::getOwnerUserId, operatorId)
                            .last("limit 1 for update"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (draft == null) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.impl.skill_package_admin_service_impl.8",
                        request.getDraftId(),
                        operatorId));
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.16"));
            }
            if (PUBLISHED.equals(draft.getStatus())) {
                PublishedCoordinate receipt = publishedReceipt(draft, request);
                packageResourceLoader.refreshAfterCommit(receipt.skillId(), receipt.versionId());
                return receipt;
            }
            if (!EDITING.equals(draft.getStatus())) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.impl.skill_package_admin_service_impl.17",
                        draft.getId(),
                        draft.getStatus()));
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.21"));
            }
            if (!Objects.equals(draft.getDraftDigest(), request.getDraftDigest())) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.impl.skill_package_admin_service_impl.18",
                        request.getDraftId(),
                        operatorId));
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.17"));
            }
            RightHandSkill skill = skillMapper
                    .selectList(Wrappers.<RightHandSkill>lambdaQuery()
                            .eq(RightHandSkill::getId, draft.getSkillId())
                            .eq(RightHandSkill::getDelFlag, NORMAL)
                            .last("limit 1 for update"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (skill == null) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.impl.skill_package_admin_service_impl.19", draft.getId()));
                throw new ServiceException(
                        Messages.get("error.application_core.businessgroup.service.business_group_service.8"));
            }
            if (versionMapper.selectCount(Wrappers.<RightHandSkillVersion>lambdaQuery()
                            .eq(RightHandSkillVersion::getSkillId, skill.getId())
                            .eq(RightHandSkillVersion::getVersionCode, request.getVersionCode()))
                    > 0) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.impl.skill_package_admin_service_impl.20",
                        skill.getId(),
                        request.getVersionCode()));
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.22"));
            }
            DraftDocument document = parseDraft(draft);
            SkillPackageAdminVO.ValidationResult validation = validatePackage(document, skill);
            if (!Boolean.TRUE.equals(validation.getValid())) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.impl.skill_package_admin_service_impl.21",
                        draft.getId(),
                        validation.getErrors().size()));
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.23"));
            }
            validatePublication(skill);
            SkillModelConfiguration configuredModels = normalizeModelConfiguration(document);
            List<Long> modelIds = skillModelService
                    .activeModels(
                            configuredModels.selectableModelCodes(), draftOutputKind(document.getDefinitionJson()))
                    .values()
                    .stream()
                    .map(RightHandAiModel::getId)
                    .toList();
            modelReferenceGuard.lockModels(modelIds);
            if (skillModelService
                            .activeModels(
                                    configuredModels.selectableModelCodes(),
                                    draftOutputKind(document.getDefinitionJson()))
                            .size()
                    != configuredModels.selectableModelCodes().size())
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.24"),
                        409);
            lockAndVerifyDraftRelations(skill, document);
            Date now = new Date();
            String operator = operator(operatorId, operatorName);
            RightHandSkillVersion version = buildVersion(skill, document, request.getVersionCode(), operator, now);
            businessGroupService.assertSkillSchemaCompatible(
                    skill.getId(), version.getInputSchemaJson(), version.getOutputSchemaJson());
            List<RightHandSkillResource> resources = buildResources(skill, version, document, operator, now);
            List<RightHandSkillRelation> relations = buildRelations(document, operator, now);
            version.setManifestJson(buildManifest(skill, version, resources));
            version.setPackageDigest(
                    SkillPackageDigestCalculator.calculate(skill.getSkillCode(), version, resources, relations));
            try {
                if (versionMapper.insert(version) != 1) {
                    log.error(Messages.get(
                            "log.application_core.skill.service.impl.skill_package_admin_service_impl.22",
                            skill.getId(),
                            request.getVersionCode()));
                    throw new ServiceException(Messages.get(
                            "error.application_core.skill.service.impl.skill_package_admin_service_impl.25"));
                }
            } catch (DuplicateKeyException error) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.impl.skill_package_admin_service_impl.23",
                        skill.getId(),
                        request.getVersionCode()));
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.22"));
            }
            for (RightHandSkillResource resource : resources) {
                resource.setSkillVersionId(version.getId());
                if (resourceMapper.insert(resource) != 1) {
                    log.error(Messages.get(
                            "log.application_core.skill.service.impl.skill_package_admin_service_impl.24",
                            version.getId(),
                            resource.getResourceKey()));
                    throw new ServiceException(Messages.get(
                            "error.application_core.skill.service.impl.skill_package_admin_service_impl.26"));
                }
            }
            for (RightHandSkillRelation relation : relations) {
                relation.setParentVersionId(version.getId());
                if (relationMapper.insert(relation) != 1) {
                    log.error(Messages.get(
                            "log.application_core.skill.service.impl.skill_package_admin_service_impl.25",
                            version.getId(),
                            relation.getRelationKey()));
                    throw new ServiceException(Messages.get(
                            "error.application_core.skill.service.impl.skill_package_admin_service_impl.27"));
                }
            }
            RightHandSkillDraft draftUpdate = new RightHandSkillDraft();
            draftUpdate.setId(draft.getId());
            String receiptJson = JSON.toJSONString(Map.of(
                    "publishedVersionId", version.getId(),
                    "versionCode", version.getVersionCode(),
                    "packageDigest", version.getPackageDigest(),
                    "sourceDraftDigest", request.getDraftDigest()));
            draftUpdate.setDraftJson(receiptJson);
            draftUpdate.setDraftDigest(SecureUtil.sha256(receiptJson));
            draftUpdate.setStatus(PUBLISHED);
            draftUpdate.setActiveKey(null);
            draftUpdate.setUpdateBy(operator);
            draftUpdate.setUpdateTime(now);
            int changed = draftMapper.update(
                    draftUpdate,
                    Wrappers.<RightHandSkillDraft>lambdaUpdate()
                            .set(RightHandSkillDraft::getActiveKey, null)
                            .eq(RightHandSkillDraft::getId, draft.getId())
                            .eq(RightHandSkillDraft::getDraftDigest, request.getDraftDigest())
                            .eq(RightHandSkillDraft::getStatus, EDITING));
            if (changed != 1) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.impl.skill_package_admin_service_impl.26", draft.getId()));
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.17"));
            }
            packageResourceLoader.refreshAfterCommit(skill.getId(), version.getId());
            return new PublishedCoordinate(skill.getId(), version.getId());
        });
        return getVersion(coordinate.versionId());
    }

    private PublishedCoordinate publishedReceipt(
            RightHandSkillDraft draft, SkillPackageAdminRequests.DraftPublishRequest request) {
        try {
            JSONObject receipt = JSON.parseObject(draft.getDraftJson());
            Long versionId = receipt.getLong("publishedVersionId");
            String versionCode = receipt.getString("versionCode");
            String sourceDigest = receipt.getString("sourceDraftDigest");
            if (versionId != null
                    && Objects.equals(versionCode, request.getVersionCode())
                    && Objects.equals(sourceDigest, request.getDraftDigest())
                    && versionMapper.selectCount(Wrappers.<RightHandSkillVersion>lambdaQuery()
                                    .eq(RightHandSkillVersion::getId, versionId)
                                    .eq(RightHandSkillVersion::getSkillId, draft.getSkillId())
                                    .eq(RightHandSkillVersion::getDelFlag, NORMAL))
                            == 1) {
                return new PublishedCoordinate(draft.getSkillId(), versionId);
            }
        } catch (RuntimeException error) {
            log.error(
                    Messages.get(
                            "log.application_core.skill.service.impl.skill_package_admin_service_impl.27",
                            draft.getId()),
                    error);
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.28"));
        }
        log.warn(Messages.get(
                "log.application_core.skill.service.impl.skill_package_admin_service_impl.28", draft.getId()));
        throw new ServiceException(
                Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.29"));
    }

    @Override
    public void activate(
            SkillPackageAdminRequests.VersionActivateRequest request, Long operatorId, String operatorName) {
        transactionTemplate.executeWithoutResult(status -> {
            RightHandSkill skill = skillMapper
                    .selectList(Wrappers.<RightHandSkill>lambdaQuery()
                            .eq(RightHandSkill::getId, request.getSkillId())
                            .eq(RightHandSkill::getDelFlag, NORMAL)
                            .last("limit 1 for update"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (skill == null) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.impl.skill_package_admin_service_impl.29",
                        request.getSkillId()));
                throw new ServiceException(
                        Messages.get("error.application_core.businessgroup.service.business_group_service.8"));
            }
            RightHandSkillVersion target = versionMapper
                    .selectList(Wrappers.<RightHandSkillVersion>lambdaQuery()
                            .eq(RightHandSkillVersion::getId, request.getVersionId())
                            .eq(RightHandSkillVersion::getSkillId, request.getSkillId())
                            .eq(RightHandSkillVersion::getDelFlag, NORMAL)
                            .last("limit 1 for update"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (target == null) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.impl.skill_package_admin_service_impl.30",
                        request.getSkillId(),
                        request.getVersionId()));
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.30"));
            }
            requirePublicPlatformVersion(skill, target);
            if (Objects.equals(skill.getCurrentVersionId(), target.getId())) {
                return;
            }
            if (!Objects.equals(skill.getCurrentVersionId(), request.getExpectedCurrentVersionId())) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.impl.skill_package_admin_service_impl.31",
                        skill.getId(),
                        request.getExpectedCurrentVersionId(),
                        skill.getCurrentVersionId()));
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.31"));
            }
            if (!ENABLED.equals(target.getStatus())) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.impl.skill_package_admin_service_impl.32",
                        request.getVersionId()));
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.32"));
            }
            if (!Objects.equals(skill.getInvocationScope(), target.getInvocationScope())) {
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.33"));
            }
            if ("PUBLIC".equals(skill.getVisibility())) {
                validatePublication(skill);
                if (StrUtil.isBlank(packageResourceLoader.readPublishedSkillMarkdown(skill.getSkillCode(), target))) {
                    throw new ServiceException(Messages.get(
                            "error.application_core.skill.service.impl.skill_package_admin_service_impl.34"));
                }
            }
            SkillModelConfiguration configuredModels = SkillModelConfiguration.from(target);
            List<Long> modelIds = skillModelService
                    .activeModels(configuredModels.selectableModelCodes(), SkillModelService.outputKind(target))
                    .values()
                    .stream()
                    .map(RightHandAiModel::getId)
                    .toList();
            modelReferenceGuard.lockModels(modelIds);
            if (!configuredModels.isValid()
                    || skillModelService
                                    .activeModels(
                                            configuredModels.selectableModelCodes(),
                                            SkillModelService.outputKind(target))
                                    .size()
                            != configuredModels.selectableModelCodes().size())
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.35"),
                        409);
            requireRelationsAvailable(skill, target);
            if ("PUBLIC".equals(skill.getVisibility())) {
                requirePublicRelationsAvailable(target);
            }
            businessGroupService.assertSkillSchemaCompatible(
                    skill.getId(), target.getInputSchemaJson(), target.getOutputSchemaJson());
            RightHandSkill update = new RightHandSkill();
            update.setId(skill.getId());
            update.setCurrentVersionId(target.getId());
            update.setExecutorType(target.getExecutorType());
            update.setModelCode(target.getModelCode());
            update.setSystemPrompt(target.getSystemPrompt());
            update.setInputSchemaJson(target.getInputSchemaJson());
            update.setOutputSchemaJson(target.getOutputSchemaJson());
            update.setDefinitionJson(target.getDefinitionJson());
            update.setMaxOutputTokens(target.getMaxOutputTokens());
            update.setContextWindowTokens(target.getContextWindowTokens());
            update.setSafetyMarginTokens(target.getSafetyMarginTokens());
            update.setConfigHash(SecureUtil.sha256(
                    skill.getSkillCode() + "|" + target.getVersionCode() + "|" + target.getPackageDigest()));
            update.setUpdateBy(operator(operatorId, operatorName));
            update.setUpdateTime(new Date());
            var updateCondition = Wrappers.<RightHandSkill>lambdaUpdate()
                    .eq(RightHandSkill::getId, skill.getId())
                    .eq(RightHandSkill::getDelFlag, NORMAL);
            if (request.getExpectedCurrentVersionId() == null) {
                updateCondition.isNull(RightHandSkill::getCurrentVersionId);
            } else {
                updateCondition.eq(RightHandSkill::getCurrentVersionId, request.getExpectedCurrentVersionId());
            }
            int changed = skillMapper.update(update, updateCondition);
            if (changed != 1) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.impl.skill_package_admin_service_impl.33",
                        skill.getId(),
                        target.getId()));
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.31"));
            }
            packageResourceLoader.refreshAfterCommit(skill.getId(), target.getId());
        });
    }

    private void requirePublicPlatformVersion(RightHandSkill skill, RightHandSkillVersion version) {
        if ("PLATFORM".equals(skill.getOwnerType())
                && "PUBLIC".equals(skill.getVisibility())
                && (!"PUBLIC".equals(version.getVisibility()) || !PUBLISHED.equals(version.getPublishStatus()))) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.36"));
        }
    }

    private SkillPackageAdminVO.ValidationResult validatePackage(
            SkillPackageAdminRequests.PackagePayload payload, RightHandSkill knownSkill) {
        SkillPackageAdminVO.ValidationResult result = new SkillPackageAdminVO.ValidationResult();
        validator.validate(payload, Default.class, SkillPackageAdminRequests.PublishReady.class).stream()
                .sorted(Comparator.comparing(
                        violation -> violation.getPropertyPath().toString()))
                .forEach(violation ->
                        issue(result.getErrors(), violation.getPropertyPath().toString(), violation.getMessage()));
        SkillModelConfiguration modelConfig = normalizeModelConfiguration(payload);
        result.setDraftDigest(SecureUtil.sha256(canonicalDraftJson(document(payload, payload.getBaseVersionId()))));
        RightHandSkill skill = knownSkill;
        try {
            if (skill == null) {
                skill = requireSkill(payload.getSkillId());
            }
        } catch (ServiceException error) {
            issue(
                    result.getErrors(),
                    "skillId",
                    Messages.get("error.application_core.businessgroup.service.business_group_service.8"));
        }
        validateJsonObject(payload.getInputSchemaJson(), "inputSchemaJson", "输入结构错误", result);
        validateJsonObject(payload.getOutputSchemaJson(), "outputSchemaJson", "输出结构错误", result);
        for (String field : List.of("inputSchemaJson", "outputSchemaJson")) {
            try {
                cn.tolim.righthand.application.core.skill.service.SkillContractExamples.validate(
                        field,
                        field.equals("inputSchemaJson") ? payload.getInputSchemaJson() : payload.getOutputSchemaJson());
            } catch (RuntimeException invalid) {
                issue(result.getErrors(), field, invalid.getMessage());
            }
        }
        validateJsonObject(
                StrUtil.blankToDefault(payload.getDefinitionJson(), "{}"), "definitionJson", "定义内容错误", result);
        validateStructuredOutputSetting(payload.getDefinitionJson(), result);
        if (skill != null && "USER".equals(skill.getOwnerType()) && "ENTRYPOINT".equals(skill.getInvocationScope())) {
            String outputKind = draftOutputKind(payload.getDefinitionJson());
            if (!"TEXT".equals(outputKind) && !"IMAGE".equals(outputKind))
                issue(
                        result.getErrors(),
                        "definitionJson.outputKind",
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.47"));
            if (payload.getRelations() != null && !payload.getRelations().isEmpty())
                issue(
                        result.getErrors(),
                        "relations",
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.48"));
        }
        if (skill != null
                && "ENTRYPOINT".equals(skill.getInvocationScope())
                && "IMAGE".equals(draftOutputKind(payload.getDefinitionJson()))) {
            if (!cn.tolim.righthand.application.core.skill.service.SkillImageExecutionContract.supportsDefinition(
                    payload.getDefinitionJson()))
                issue(
                        result.getErrors(),
                        "definitionJson.capabilityCode",
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.49"));
            if (!cn.tolim.righthand.application.core.skill.service.SkillImageExecutionContract.supportsSchemas(
                    payload.getInputSchemaJson(), payload.getOutputSchemaJson()))
                issue(
                        result.getErrors(),
                        "inputSchemaJson",
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.50"));
        }
        if (skill != null
                && "PROMPT".equals(skill.getExecutorType())
                && Set.of("INTERNAL", "ENTRYPOINT").contains(skill.getInvocationScope())) {
            try {
                if ("TEXT".equals(draftOutputKind(payload.getDefinitionJson()))) {
                    try {
                        cn.tolim.righthand.application.core.skill.service.SkillMethodInputContract.objectParameters(
                                payload.getInputSchemaJson());
                    } catch (RuntimeException invalid) {
                        issue(result.getErrors(), "inputSchemaJson", invalid.getMessage());
                    }
                    cn.tolim.righthand.application.core.skill.service.SkillMethodOutputContract.validateForPublication(
                            payload.getDefinitionJson(), payload.getOutputSchemaJson());
                }
            } catch (RuntimeException invalid) {
                issue(result.getErrors(), "outputSchemaJson", invalid.getMessage());
            }
        }
        if (payload.getContextWindowTokens() != null
                && payload.getMaxOutputTokens() != null
                && payload.getSafetyMarginTokens() != null
                && (long) payload.getMaxOutputTokens() + payload.getSafetyMarginTokens()
                        >= payload.getContextWindowTokens()) {
            issue(
                    result.getErrors(),
                    "contextWindowTokens",
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.51"));
        }
        if (!modelConfig.isValid()) {
            issue(
                    result.getErrors(),
                    "defaultModelCode",
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.52"));
        } else if (skillModelService
                        .activeModels(modelConfig.selectableModelCodes(), draftOutputKind(payload.getDefinitionJson()))
                        .size()
                != modelConfig.selectableModelCodes().size()) {
            issue(
                    result.getErrors(),
                    "selectableModelCodes",
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.53"));
        }
        if (StrUtil.isNotBlank(payload.getModelConfigJson())
                && parseModelConfig(payload.getModelConfigJson()) == null) {
            issue(
                    result.getErrors(),
                    "modelConfigJson",
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.54"));
        }
        if (StrUtil.isBlank(payload.getSystemPrompt())) {
            issue(
                    result.getErrors(),
                    "systemPrompt",
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.55"));
        }
        if (StrUtil.isBlank(payload.getSkillMarkdown())) {
            issue(
                    result.getErrors(),
                    "skillMarkdown",
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.56"));
        }
        validateResources(payload.getResources(), result);
        validateDocumentReferences(payload, result);
        if (skill != null) {
            if (!baseVersionValid(skill, payload.getBaseVersionId())) {
                issue(
                        result.getErrors(),
                        "baseVersionId",
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.13"));
            }
            validateRelations(skill, payload, result);
        }
        result.setValid(result.getErrors().isEmpty());
        return result;
    }

    private void validateDocumentReferences(
            SkillPackageAdminRequests.PackagePayload payload, SkillPackageAdminVO.ValidationResult result) {
        Map<String, String> documents = new LinkedHashMap<>();
        Map<String, String> fields = new LinkedHashMap<>();
        documents.put("SKILL.md", payload.getSkillMarkdown());
        documents.put("system_prompt.md", payload.getSystemPrompt());
        fields.put("SKILL.md", "skillMarkdown");
        fields.put("system_prompt.md", "systemPrompt");
        List<SkillPackageAdminRequests.ResourceItem> resources = safeResources(payload.getResources());
        for (int index = 0; index < resources.size(); index++) {
            SkillPackageAdminRequests.ResourceItem resource = resources.get(index);
            if (resource == null) continue;
            String path = normalizedResourcePath(resource);
            if (safeReferencePath(path)) {
                documents.put(path, resource.getContent());
                fields.put(path, "resources[" + index + "].content");
            }
        }
        for (PackageDocumentReferences.MissingReference reference : PackageDocumentReferences.validate(documents)) {
            issue(
                    result.getErrors(),
                    fields.get(reference.sourcePath()),
                    Messages.get(
                            "error.application_core.runtime.service.runtime_agent_admin_service.68",
                            reference.line(),
                            reference.targetPath()));
        }
    }

    private static String draftOutputKind(String definitionJson) {
        if (StrUtil.isBlank(definitionJson)) return "TEXT";
        try {
            String value = JSON.parseObject(definitionJson).getString("outputKind");
            String kind = StrUtil.blankToDefault(value, "TEXT").toUpperCase(java.util.Locale.ROOT);
            return Set.of("TEXT", "IMAGE", "VIDEO").contains(kind) ? kind : "INVALID";
        } catch (RuntimeException error) {
            return "INVALID";
        }
    }

    private void requireDraftShape(SkillPackageAdminRequests.PackagePayload payload) {
        validator.validate(payload, Default.class).stream()
                .sorted(Comparator.comparing(
                        violation -> violation.getPropertyPath().toString()))
                .map(ConstraintViolation::getMessage)
                .findFirst()
                .ifPresent(message -> {
                    throw new ServiceException(message);
                });
        SkillPackageAdminVO.ValidationResult result = new SkillPackageAdminVO.ValidationResult();
        if (StrUtil.isNotBlank(payload.getInputSchemaJson())) {
            validateJsonObject(payload.getInputSchemaJson(), "inputSchemaJson", "输入结构错误", result);
        }
        if (StrUtil.isNotBlank(payload.getOutputSchemaJson())) {
            validateJsonObject(payload.getOutputSchemaJson(), "outputSchemaJson", "输出结构错误", result);
        }
        if (StrUtil.isNotBlank(payload.getDefinitionJson())) {
            validateJsonObject(payload.getDefinitionJson(), "definitionJson", "定义内容错误", result);
            validateStructuredOutputSetting(payload.getDefinitionJson(), result);
        }
        if (StrUtil.isNotBlank(payload.getModelConfigJson())
                && parseModelConfig(payload.getModelConfigJson()) == null) {
            issue(
                    result.getErrors(),
                    "modelConfigJson",
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.54"));
        }
        validateResources(payload.getResources(), result);
        if (!result.getErrors().isEmpty()) {
            throw new ServiceException(result.getErrors().get(0).getMessage());
        }
    }

    private void validateResources(
            List<SkillPackageAdminRequests.ResourceItem> source, SkillPackageAdminVO.ValidationResult result) {
        List<SkillPackageAdminRequests.ResourceItem> resources = source == null ? List.of() : source;
        Set<String> keys = new HashSet<>();
        Set<String> paths = new HashSet<>();
        long totalBytes = 0;
        for (int index = 0; index < resources.size(); index++) {
            SkillPackageAdminRequests.ResourceItem resource = resources.get(index);
            String field = "resources[" + index + "]";
            if (resource == null) {
                issue(
                        result.getErrors(),
                        field,
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.57"));
                continue;
            }
            if (StrUtil.isBlank(resource.getResourceKey())) {
                issue(
                        result.getErrors(),
                        field + ".resourceKey",
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.58"));
            } else if (!keys.add(resource.getResourceKey())) {
                issue(
                        result.getErrors(),
                        field + ".resourceKey",
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.59"));
            }
            String filePath = normalizedResourcePath(resource);
            if (!safeReferencePath(filePath) || !paths.add(filePath)) {
                issue(
                        result.getErrors(),
                        field + ".filePath",
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.60"));
            }
            String resourceType = StrUtil.blankToDefault(resource.getResourceType(), "REFERENCE")
                    .toUpperCase();
            if (!RESOURCE_TYPES.contains(resourceType)) {
                issue(
                        result.getErrors(),
                        field + ".resourceType",
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.61"));
            }
            String mimeType = StrUtil.blankToDefault(resource.getMimeType(), "text/markdown")
                    .toLowerCase();
            if (!MIME_TYPES.contains(mimeType)) {
                issue(
                        result.getErrors(),
                        field + ".mimeType",
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.62"));
            }
            long contentBytes = value(resource.getContent()).getBytes(StandardCharsets.UTF_8).length;
            if (contentBytes > MAX_SINGLE_RESOURCE_BYTES) {
                issue(
                        result.getErrors(),
                        field + ".content",
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.63"));
            }
            totalBytes += contentBytes;
            validateRouteJson(resource.getRouteJson(), field + ".routeJson", result);
        }
        if (totalBytes > MAX_RESOURCE_BYTES) {
            issue(
                    result.getErrors(),
                    "resources",
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.64"));
        }
        if (resources.isEmpty()) {
            issue(
                    result.getWarnings(),
                    "resources",
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.65"));
        }
    }

    private void validateRouteJson(String text, String field, SkillPackageAdminVO.ValidationResult result) {
        try {
            JSONObject route = JSON.parseObject(StrUtil.blankToDefault(text, "{}"));
            if (route == null) {
                throw new IllegalArgumentException();
            }
            Object always = route.get("always");
            if (always != null && !(always instanceof Boolean)) {
                issue(
                        result.getErrors(),
                        field,
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.66"));
            }
            validateStringArray(route.get("operations"), field, result);
            validateStringArray(route.get("keywords"), field, result);
        } catch (RuntimeException error) {
            issue(
                    result.getErrors(),
                    field,
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.67"));
        }
    }

    private void validateStringArray(Object value, String field, SkillPackageAdminVO.ValidationResult result) {
        if (value == null) {
            return;
        }
        if (!(value instanceof JSONArray array)
                || array.stream()
                        .anyMatch(item ->
                                !(item instanceof String text) || StrUtil.isBlank(text) || text.length() > 100)) {
            issue(
                    result.getErrors(),
                    field,
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.68"));
        }
    }

    private void validateRelations(
            RightHandSkill skill,
            SkillPackageAdminRequests.PackagePayload payload,
            SkillPackageAdminVO.ValidationResult result) {
        List<SkillPackageAdminRequests.RelationItem> relations =
                payload.getRelations() == null ? List.of() : payload.getRelations();
        Set<Long> childSkillIds = relations.stream()
                .filter(Objects::nonNull)
                .map(SkillPackageAdminRequests.RelationItem::getChildSkillId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<Long> childVersionIds = relations.stream()
                .filter(Objects::nonNull)
                .map(SkillPackageAdminRequests.RelationItem::getChildVersionId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, RightHandSkill> children = childSkillIds.isEmpty()
                ? Map.of()
                : skillMapper
                        .selectList(Wrappers.<RightHandSkill>lambdaQuery()
                                .select(
                                        RightHandSkill::getId,
                                        RightHandSkill::getSkillCode,
                                        RightHandSkill::getOwnerType,
                                        RightHandSkill::getOwnerUserId,
                                        RightHandSkill::getVisibility,
                                        RightHandSkill::getInvocationScope,
                                        RightHandSkill::getStatus,
                                        RightHandSkill::getDelFlag)
                                .in(RightHandSkill::getId, childSkillIds))
                        .stream()
                        .collect(Collectors.toMap(RightHandSkill::getId, Function.identity()));
        Map<Long, RightHandSkillVersion> childVersions = childVersionIds.isEmpty()
                ? Map.of()
                : versionMapper
                        .selectList(Wrappers.<RightHandSkillVersion>lambdaQuery()
                                .select(
                                        RightHandSkillVersion::getId,
                                        RightHandSkillVersion::getSkillId,
                                        RightHandSkillVersion::getPublishStatus,
                                        RightHandSkillVersion::getInvocationScope,
                                        RightHandSkillVersion::getStatus,
                                        RightHandSkillVersion::getDelFlag)
                                .in(RightHandSkillVersion::getId, childVersionIds))
                        .stream()
                        .collect(Collectors.toMap(RightHandSkillVersion::getId, Function.identity()));
        Set<String> keys = new HashSet<>();
        for (int index = 0; index < relations.size(); index++) {
            SkillPackageAdminRequests.RelationItem relation = relations.get(index);
            String field = "relations[" + index + "]";
            if (relation == null) {
                issue(
                        result.getErrors(),
                        field,
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.69"));
                continue;
            }
            if (!keys.add(relation.getRelationKey())) {
                issue(
                        result.getErrors(),
                        field + ".relationKey",
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.70"));
            }
            if (Objects.equals(relation.getChildSkillId(), skill.getId())) {
                issue(
                        result.getErrors(),
                        field,
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.71"));
                continue;
            }
            RightHandSkill child = children.get(relation.getChildSkillId());
            RightHandSkillVersion childVersion = childVersions.get(relation.getChildVersionId());
            if (child == null
                    || childVersion == null
                    || !Objects.equals(child.getId(), childVersion.getSkillId())
                    || !"INTERNAL".equals(child.getInvocationScope())
                    || !ENABLED.equals(child.getStatus())
                    || !NORMAL.equals(child.getDelFlag())
                    || !"INTERNAL".equals(childVersion.getInvocationScope())
                    || !Set.of("PRIVATE", PUBLISHED).contains(childVersion.getPublishStatus())
                    || !ENABLED.equals(childVersion.getStatus())
                    || !NORMAL.equals(childVersion.getDelFlag())
                    || !relationVisibleToParent(skill, child)) {
                issue(
                        result.getErrors(),
                        field,
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.40"));
            } else if (!Objects.equals(relation.getRelationKey(), child.getSkillCode())) {
                issue(
                        result.getErrors(),
                        field + ".relationKey",
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.72"));
            } else if ("PUBLIC".equals(skill.getVisibility())
                    && (!"PUBLIC".equals(child.getVisibility())
                            || !Set.of("PLATFORM", "USER").contains(child.getOwnerType()))) {
                issue(
                        result.getErrors(),
                        field,
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.73"));
            }
        }
        Set<String> requiredChildren = new HashSet<>(requiredChildren(payload.getDefinitionJson()));
        requiredChildren.addAll(platformRequiredChildren(skill));
        requiredChildren.forEach(required -> {
            boolean present = relations.stream()
                    .filter(Objects::nonNull)
                    .anyMatch(relation -> required.equals(relation.getRelationKey())
                            && Boolean.TRUE.equals(relation.getRequiredFlag()));
            if (!present) {
                issue(
                        result.getErrors(),
                        "relations",
                        Messages.get(
                                "error.application_core.skill.service.impl.skill_package_admin_service_impl.74",
                                required));
            }
        });
        if (!childVersionIds.isEmpty() && relationGraphReachesSkill(childVersionIds, skill.getId())) {
            issue(
                    result.getErrors(),
                    "relations",
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.75"));
        }
    }

    private Set<String> platformRequiredChildren(RightHandSkill skill) {
        if ("screenplay".equals(skill.getSkillCode())) {
            return Set.of("screenplay_write", "screenplay_review");
        }
        return Set.of();
    }

    private boolean relationGraphReachesSkill(Set<Long> startVersionIds, Long targetSkillId) {
        Set<Long> visited = new HashSet<>();
        Set<Long> frontier = new HashSet<>(startVersionIds);
        int depth = 0;
        while (!frontier.isEmpty()) {
            if (++depth > 32 || visited.size() + frontier.size() > 256) {
                return true;
            }
            visited.addAll(frontier);
            List<RightHandSkillRelation> nextRelations =
                    relationMapper.selectList(Wrappers.<RightHandSkillRelation>lambdaQuery()
                            .select(RightHandSkillRelation::getChildSkillId, RightHandSkillRelation::getChildVersionId)
                            .in(RightHandSkillRelation::getParentVersionId, frontier)
                            .eq(RightHandSkillRelation::getDelFlag, NORMAL));
            if (nextRelations.stream()
                    .anyMatch(relation -> Objects.equals(relation.getChildSkillId(), targetSkillId))) {
                return true;
            }
            frontier = nextRelations.stream()
                    .map(RightHandSkillRelation::getChildVersionId)
                    .filter(Objects::nonNull)
                    .filter(versionId -> !visited.contains(versionId))
                    .collect(Collectors.toSet());
        }
        return false;
    }

    private List<String> requiredChildren(String definitionJson) {
        try {
            JSONArray children = JSON.parseObject(StrUtil.blankToDefault(definitionJson, "{}"))
                    .getJSONArray("children");
            if (children == null) {
                return List.of();
            }
            return children.stream()
                    .filter(String.class::isInstance)
                    .map(String.class::cast)
                    .toList();
        } catch (RuntimeException ignored) {
            return List.of();
        }
    }

    private void validateJsonObject(
            String text, String field, String message, SkillPackageAdminVO.ValidationResult result) {
        try {
            if (JSON.parseObject(text) == null) {
                issue(result.getErrors(), field, message);
            }
        } catch (RuntimeException error) {
            issue(result.getErrors(), field, message);
        }
    }

    private void validateStructuredOutputSetting(String definitionJson, SkillPackageAdminVO.ValidationResult result) {
        try {
            JSONObject definition = JSON.parseObject(StrUtil.blankToDefault(definitionJson, "{}"));
            Object configured = definition == null ? null : definition.get("structuredOutputEnabled");
            if (configured != null && !(configured instanceof Boolean)) {
                issue(
                        result.getErrors(),
                        "definitionJson.structuredOutputEnabled",
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.76"));
            }
        } catch (RuntimeException ignored) {
        }
    }

    private RightHandSkillVersion buildVersion(
            RightHandSkill skill, DraftDocument document, String versionCode, String operator, Date now) {
        RightHandSkillVersion version = new RightHandSkillVersion();
        version.setSkillId(skill.getId());
        version.setVersionCode(versionCode);
        version.setVisibility(skill.getVisibility());
        version.setInvocationScope(skill.getInvocationScope());
        version.setPublishStatus("PUBLIC".equals(skill.getVisibility()) ? "PUBLISHED" : "PRIVATE");
        version.setExecutorType(skill.getExecutorType());
        SkillModelConfiguration modelConfig = normalizeModelConfiguration(document);
        version.setModelCode(modelConfig.defaultModelCode());
        version.setModelConfigJson(preservedModelConfigJson(document, modelConfig));
        version.setInputSchemaJson(document.getInputSchemaJson());
        version.setOutputSchemaJson(document.getOutputSchemaJson());
        version.setSystemPrompt(document.getSystemPrompt());
        version.setDefinitionJson(StrUtil.blankToDefault(document.getDefinitionJson(), "{}"));
        version.setMaxOutputTokens(document.getMaxOutputTokens());
        version.setContextWindowTokens(document.getContextWindowTokens());
        version.setSafetyMarginTokens(document.getSafetyMarginTokens());
        version.setStatus(ENABLED);
        version.setDelFlag(NORMAL);
        version.setCreateBy(operator);
        version.setCreateTime(now);
        version.setUpdateBy(operator);
        version.setUpdateTime(now);
        version.setRemark("后台发布的不可变版本");
        return version;
    }

    private List<RightHandSkillResource> buildResources(
            RightHandSkill skill, RightHandSkillVersion version, DraftDocument document, String operator, Date now) {
        List<RightHandSkillResource> result = new ArrayList<>();
        RightHandSkillResource skillDocument = new RightHandSkillResource();
        skillDocument.setResourceKey(SKILL_DOCUMENT_KEY);
        skillDocument.setResourceType("PACKAGE");
        skillDocument.setObjectKey("database:skills/" + skill.getOwnerType().toLowerCase()
                + "/" + ownerPartition(skill) + "/" + skill.getSkillCode() + "/"
                + version.getVersionCode() + "/SKILL.md");
        skillDocument.setContentText(document.getSkillMarkdown());
        skillDocument.setContentDigest(SecureUtil.sha256(document.getSkillMarkdown()));
        skillDocument.setMimeType("text/markdown");
        skillDocument.setSizeBytes((long) document.getSkillMarkdown().getBytes(StandardCharsets.UTF_8).length);
        skillDocument.setRouteJson("{}");
        skillDocument.setStatus(ENABLED);
        skillDocument.setDelFlag(NORMAL);
        skillDocument.setCreateBy(operator);
        skillDocument.setCreateTime(now);
        skillDocument.setUpdateBy(operator);
        skillDocument.setUpdateTime(now);
        result.add(skillDocument);
        for (SkillPackageAdminRequests.ResourceItem item : safeResources(document.getResources())) {
            RightHandSkillResource resource = new RightHandSkillResource();
            resource.setResourceKey(StrUtil.trim(item.getResourceKey()));
            resource.setResourceType(
                    StrUtil.blankToDefault(item.getResourceType(), "REFERENCE").toUpperCase());
            resource.setObjectKey("database:skills/" + skill.getOwnerType().toLowerCase()
                    + "/" + ownerPartition(skill) + "/" + skill.getSkillCode() + "/"
                    + version.getVersionCode() + "/" + normalizedResourcePath(item));
            resource.setContentText(item.getContent());
            resource.setContentDigest(SecureUtil.sha256(item.getContent()));
            resource.setMimeType(
                    StrUtil.blankToDefault(item.getMimeType(), "text/markdown").toLowerCase());
            resource.setSizeBytes((long) item.getContent().getBytes(StandardCharsets.UTF_8).length);
            resource.setRouteJson(compactObject(StrUtil.blankToDefault(item.getRouteJson(), "{}")));
            resource.setStatus(ENABLED);
            resource.setDelFlag(NORMAL);
            resource.setCreateBy(operator);
            resource.setCreateTime(now);
            resource.setUpdateBy(operator);
            resource.setUpdateTime(now);
            result.add(resource);
        }
        return result;
    }

    private List<RightHandSkillRelation> buildRelations(DraftDocument document, String operator, Date now) {
        List<RightHandSkillRelation> result = new ArrayList<>();
        for (SkillPackageAdminRequests.RelationItem item : safeRelations(document.getRelations())) {
            RightHandSkillRelation relation = new RightHandSkillRelation();
            relation.setChildSkillId(item.getChildSkillId());
            relation.setChildVersionId(item.getChildVersionId());
            relation.setRelationType("CHILD");
            relation.setRelationKey(StrUtil.trim(item.getRelationKey()));
            relation.setRequiredFlag(!Boolean.FALSE.equals(item.getRequiredFlag()));
            relation.setDelFlag(NORMAL);
            relation.setCreateBy(operator);
            relation.setCreateTime(now);
            relation.setUpdateBy(operator);
            relation.setUpdateTime(now);
            result.add(relation);
        }
        return result;
    }

    private String buildManifest(
            RightHandSkill skill, RightHandSkillVersion version, List<RightHandSkillResource> resources) {
        Map<String, Object> manifest = new LinkedHashMap<>();
        manifest.put("formatVersion", "2");
        manifest.put("code", skill.getSkillCode());
        manifest.put("version", version.getVersionCode());
        manifest.put("invocationScope", version.getInvocationScope());
        manifest.put("source", "DATABASE");
        manifest.put("digestAlgorithm", SkillPackageDigestCalculator.ALGORITHM_V3);
        RightHandSkillResource skillDocument = resources.stream()
                .filter(resource -> SKILL_DOCUMENT_KEY.equals(resource.getResourceKey()))
                .findFirst()
                .orElseThrow(() -> new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.37")));
        Map<String, Object> files = new LinkedHashMap<>();
        files.put("skill", Map.of("path", "SKILL.md", "digest", skillDocument.getContentDigest()));
        files.put(
                "systemPrompt",
                Map.of("path", "system_prompt.md", "digest", SecureUtil.sha256(version.getSystemPrompt())));
        manifest.put("files", files);
        manifest.put(
                "resources",
                resources.stream()
                        .filter(resource -> !SKILL_DOCUMENT_KEY.equals(resource.getResourceKey()))
                        .map(resource -> Map.of(
                                "key",
                                resource.getResourceKey(),
                                "digest",
                                resource.getContentDigest(),
                                "path",
                                relativeObjectPath(resource.getObjectKey()),
                                "route",
                                JSON.parseObject(resource.getRouteJson())))
                        .toList());
        return JSON.toJSONString(manifest);
    }

    private void requireRelationsAvailable(RightHandSkill parent, RightHandSkillVersion parentVersion) {
        List<RightHandSkillRelation> relations =
                relationMapper.selectList(Wrappers.<RightHandSkillRelation>lambdaQuery()
                        .eq(RightHandSkillRelation::getParentVersionId, parentVersion.getId())
                        .eq(RightHandSkillRelation::getRelationType, "CHILD")
                        .eq(RightHandSkillRelation::getDelFlag, NORMAL)
                        .orderByAsc(RightHandSkillRelation::getId)
                        .last("for update"));
        Set<String> requiredChildren = new HashSet<>(requiredChildren(parentVersion.getDefinitionJson()));
        requiredChildren.addAll(platformRequiredChildren(parent));
        for (String required : requiredChildren) {
            boolean present = relations.stream()
                    .anyMatch(relation -> required.equals(relation.getRelationKey())
                            && Boolean.TRUE.equals(relation.getRequiredFlag()));
            if (!present) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.impl.skill_package_admin_service_impl.34",
                        parentVersion.getId(),
                        required));
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.38"));
            }
        }
        Set<Long> skillIds =
                relations.stream().map(RightHandSkillRelation::getChildSkillId).collect(Collectors.toSet());
        Set<Long> versionIds = relations.stream()
                .map(RightHandSkillRelation::getChildVersionId)
                .collect(Collectors.toSet());
        Map<Long, RightHandSkill> children = skillIds.isEmpty()
                ? Map.of()
                : skillMapper
                        .selectList(Wrappers.<RightHandSkill>lambdaQuery()
                                .in(RightHandSkill::getId, skillIds)
                                .orderByAsc(RightHandSkill::getId)
                                .last("for update"))
                        .stream()
                        .collect(Collectors.toMap(RightHandSkill::getId, Function.identity()));
        Map<Long, RightHandSkillVersion> versions = versionIds.isEmpty()
                ? Map.of()
                : versionMapper
                        .selectList(Wrappers.<RightHandSkillVersion>lambdaQuery()
                                .in(RightHandSkillVersion::getId, versionIds)
                                .orderByAsc(RightHandSkillVersion::getId)
                                .last("for update"))
                        .stream()
                        .collect(Collectors.toMap(RightHandSkillVersion::getId, Function.identity()));
        SkillModelConfiguration modelConfig = SkillModelConfiguration.from(parentVersion);
        if (!modelConfig.isValid()
                || skillModelService
                                .activeModels(
                                        modelConfig.selectableModelCodes(), SkillModelService.outputKind(parentVersion))
                                .size()
                        != modelConfig.selectableModelCodes().size()) {
            log.warn(Messages.get(
                    "log.application_core.skill.service.impl.skill_package_admin_service_impl.35",
                    parentVersion.getId(),
                    parentVersion.getModelCode()));
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.39"));
        }
        Map<String, RightHandSkillVersion> packages = new LinkedHashMap<>();
        packages.put(parent.getSkillCode(), parentVersion);
        List<RightHandSkillVersion> childVersions = new ArrayList<>();
        for (RightHandSkillRelation relation : relations) {
            RightHandSkill child = children.get(relation.getChildSkillId());
            RightHandSkillVersion version = versions.get(relation.getChildVersionId());
            if (child == null
                    || version == null
                    || !Objects.equals(version.getSkillId(), child.getId())
                    || !Objects.equals(relation.getRelationKey(), child.getSkillCode())
                    || !"INTERNAL".equals(child.getInvocationScope())
                    || !ENABLED.equals(child.getStatus())
                    || !NORMAL.equals(child.getDelFlag())
                    || !"INTERNAL".equals(version.getInvocationScope())
                    || !Set.of("PRIVATE", PUBLISHED).contains(version.getPublishStatus())
                    || !ENABLED.equals(version.getStatus())
                    || !NORMAL.equals(version.getDelFlag())
                    || !relationVisibleToParent(parent, child)) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.impl.skill_package_admin_service_impl.36",
                        parentVersion.getId(),
                        relation.getRelationKey()));
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.40"));
            }
            packages.put(child.getSkillCode(), version);
            childVersions.add(version);
        }
        requireModelsAvailable(
                childVersions,
                Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.46"));
        packageResourceLoader.verifyVersions(packages);
    }

    private void lockAndVerifyDraftRelations(RightHandSkill parent, DraftDocument document) {
        List<SkillPackageAdminRequests.RelationItem> relations = safeRelations(document.getRelations());
        Set<Long> childSkillIds = relations.stream()
                .filter(Objects::nonNull)
                .map(SkillPackageAdminRequests.RelationItem::getChildSkillId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<Long> childVersionIds = relations.stream()
                .filter(Objects::nonNull)
                .map(SkillPackageAdminRequests.RelationItem::getChildVersionId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (childSkillIds.isEmpty() && childVersionIds.isEmpty()) return;
        Map<Long, RightHandSkill> children = skillMapper
                .selectList(Wrappers.<RightHandSkill>lambdaQuery()
                        .in(RightHandSkill::getId, childSkillIds)
                        .orderByAsc(RightHandSkill::getId)
                        .last("for update"))
                .stream()
                .collect(Collectors.toMap(RightHandSkill::getId, Function.identity()));
        Map<Long, RightHandSkillVersion> versions = versionMapper
                .selectList(Wrappers.<RightHandSkillVersion>lambdaQuery()
                        .in(RightHandSkillVersion::getId, childVersionIds)
                        .orderByAsc(RightHandSkillVersion::getId)
                        .last("for update"))
                .stream()
                .collect(Collectors.toMap(RightHandSkillVersion::getId, Function.identity()));
        Map<String, RightHandSkillVersion> packages = new LinkedHashMap<>();
        for (SkillPackageAdminRequests.RelationItem relation : relations) {
            RightHandSkill child = relation == null ? null : children.get(relation.getChildSkillId());
            RightHandSkillVersion version = relation == null ? null : versions.get(relation.getChildVersionId());
            if (child == null
                    || version == null
                    || !Objects.equals(version.getSkillId(), child.getId())
                    || !Objects.equals(relation.getRelationKey(), child.getSkillCode())
                    || !"INTERNAL".equals(child.getInvocationScope())
                    || !ENABLED.equals(child.getStatus())
                    || !NORMAL.equals(child.getDelFlag())
                    || !"INTERNAL".equals(version.getInvocationScope())
                    || !Set.of("PRIVATE", PUBLISHED).contains(version.getPublishStatus())
                    || !ENABLED.equals(version.getStatus())
                    || !NORMAL.equals(version.getDelFlag())
                    || !relationVisibleToParent(parent, child)
                    || ("PUBLIC".equals(parent.getVisibility())
                            && (!"PUBLIC".equals(child.getVisibility())
                                    || !Set.of("PLATFORM", "USER").contains(child.getOwnerType())))) {
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.41"),
                        409);
            }
            if (packages.put(child.getSkillCode(), version) != null) {
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.42"),
                        409);
            }
        }
        requireModelsAvailable(
                versions.values(),
                Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.46"));
        packageResourceLoader.verifyVersions(packages);
    }

    private void requireModelsAvailable(java.util.Collection<RightHandSkillVersion> versions, String message) {
        if (versions == null || versions.isEmpty()) return;
        Set<Long> modelIds = new LinkedHashSet<>();
        for (RightHandSkillVersion version : versions) {
            SkillModelConfiguration config = SkillModelConfiguration.from(version);
            if (!config.isValid()) throw new ServiceException(message);
            modelIds.addAll(
                    skillModelService
                            .activeModels(config.selectableModelCodes(), SkillModelService.outputKind(version))
                            .values()
                            .stream()
                            .map(RightHandAiModel::getId)
                            .toList());
        }
        List<Long> sortedModelIds = modelIds.stream().sorted().toList();
        for (int offset = 0; offset < sortedModelIds.size(); offset += 100) {
            modelReferenceGuard.lockModels(
                    sortedModelIds.subList(offset, Math.min(offset + 100, sortedModelIds.size())));
        }
        for (RightHandSkillVersion version : versions) {
            SkillModelConfiguration config = SkillModelConfiguration.from(version);
            if (skillModelService
                            .activeModels(config.selectableModelCodes(), SkillModelService.outputKind(version))
                            .size()
                    != config.selectableModelCodes().size()) {
                throw new ServiceException(message);
            }
        }
    }

    private static boolean relationVisibleToParent(RightHandSkill parent, RightHandSkill child) {
        if (parent == null || child == null) return false;
        if ("PUBLIC".equals(child.getVisibility())) return true;
        if (!"PRIVATE".equals(child.getVisibility())) return false;
        if ("PLATFORM".equals(parent.getOwnerType())) {
            return "PLATFORM".equals(child.getOwnerType());
        }
        return "USER".equals(parent.getOwnerType())
                && "USER".equals(child.getOwnerType())
                && Objects.equals(parent.getOwnerUserId(), child.getOwnerUserId());
    }

    private SkillPackageAdminVO.VersionDetail toVersionDetail(
            RightHandSkill skill, RightHandSkillVersion version, String skillMarkdown) {
        SkillPackageAdminVO.VersionDetail result = new SkillPackageAdminVO.VersionDetail();
        result.setId(version.getId());
        result.setSkillId(version.getSkillId());
        result.setSkillCode(skill.getSkillCode());
        result.setVersionCode(version.getVersionCode());
        result.setVisibility(version.getVisibility());
        result.setInvocationScope(version.getInvocationScope());
        result.setPublishStatus(version.getPublishStatus());
        result.setExecutorType(version.getExecutorType());
        SkillModelConfiguration modelConfig = SkillModelConfiguration.from(version);
        result.setModelCode(modelConfig.defaultModelCode());
        result.setModelConfigJson(version.getModelConfigJson());
        result.setDefaultModelCode(modelConfig.defaultModelCode());
        result.setSelectableModelCodes(modelConfig.selectableModelCodes());
        result.setPackageDigest(version.getPackageDigest());
        result.setManifestJson(version.getManifestJson());
        result.setInputSchemaJson(version.getInputSchemaJson());
        result.setOutputSchemaJson(version.getOutputSchemaJson());
        result.setSystemPrompt(version.getSystemPrompt());
        result.setDefinitionJson(version.getDefinitionJson());
        result.setMaxOutputTokens(version.getMaxOutputTokens());
        result.setContextWindowTokens(version.getContextWindowTokens());
        result.setSafetyMarginTokens(version.getSafetyMarginTokens());
        result.setStatus(version.getStatus());
        result.setCurrent(Objects.equals(skill.getCurrentVersionId(), version.getId()));
        result.setCreateBy(version.getCreateBy());
        result.setCreateTime(version.getCreateTime());
        List<RightHandSkillResource> resources = selectPublishedResources(version);
        result.setSkillMarkdown(skillMarkdown);
        result.setResources(toResources(skill.getSkillCode(), version, resources));
        result.setRelations(loadRelationItems(version.getId()));
        return result;
    }

    private List<SkillPackageAdminVO.ResourceItem> toResources(
            String skillCode, RightHandSkillVersion version, List<RightHandSkillResource> resources) {
        List<SkillPackageAdminVO.ResourceItem> result = new ArrayList<>();
        Set<String> editableResourcePaths = new HashSet<>();
        for (RightHandSkillResource resource : resources) {
            if (SKILL_DOCUMENT_KEY.equals(resource.getResourceKey())) continue;
            SkillPackageAdminVO.ResourceItem item = toResource(skillCode, version, resource);
            requireUniqueEditableResourcePath(editableResourcePaths, item.getFilePath());
            result.add(item);
        }
        return List.copyOf(result);
    }

    private SkillPackageAdminVO.ResourceItem toResource(
            String skillCode, RightHandSkillVersion version, RightHandSkillResource resource) {
        SkillPackageAdminVO.ResourceItem result = new SkillPackageAdminVO.ResourceItem();
        result.setId(resource.getId());
        result.setResourceKey(resource.getResourceKey());
        result.setFilePath(editableResourcePath(resource));
        result.setResourceType(resource.getResourceType());
        result.setObjectKey(resource.getObjectKey());
        result.setContentDigest(resource.getContentDigest());
        result.setMimeType(resource.getMimeType());
        result.setSizeBytes(resource.getSizeBytes());
        result.setRouteJson(resource.getRouteJson());
        result.setContent(packageResourceLoader.readPublishedResource(skillCode, version, resource));
        return result;
    }

    private List<RightHandSkillResource> selectPublishedResources(RightHandSkillVersion version) {
        var query = Wrappers.<RightHandSkillResource>lambdaQuery();
        if (packageResourceLoader.isDatabasePackage(version)) {
            query.select(
                    RightHandSkillResource::getId,
                    RightHandSkillResource::getSkillVersionId,
                    RightHandSkillResource::getResourceKey,
                    RightHandSkillResource::getResourceType,
                    RightHandSkillResource::getObjectKey,
                    RightHandSkillResource::getContentDigest,
                    RightHandSkillResource::getMimeType,
                    RightHandSkillResource::getSizeBytes,
                    RightHandSkillResource::getRouteJson,
                    RightHandSkillResource::getContentText,
                    RightHandSkillResource::getStatus,
                    RightHandSkillResource::getDelFlag);
        } else {
            query.select(
                    RightHandSkillResource::getId,
                    RightHandSkillResource::getSkillVersionId,
                    RightHandSkillResource::getResourceKey,
                    RightHandSkillResource::getResourceType,
                    RightHandSkillResource::getObjectKey,
                    RightHandSkillResource::getContentDigest,
                    RightHandSkillResource::getMimeType,
                    RightHandSkillResource::getSizeBytes,
                    RightHandSkillResource::getRouteJson,
                    RightHandSkillResource::getStatus,
                    RightHandSkillResource::getDelFlag);
        }
        return resourceMapper.selectList(query.eq(RightHandSkillResource::getSkillVersionId, version.getId())
                .eq(RightHandSkillResource::getDelFlag, NORMAL)
                .orderByAsc(RightHandSkillResource::getId));
    }

    private List<SkillPackageAdminVO.RelationItem> loadRelationItems(Long parentVersionId) {
        List<RightHandSkillRelation> relations =
                relationMapper.selectList(Wrappers.<RightHandSkillRelation>lambdaQuery()
                        .eq(RightHandSkillRelation::getParentVersionId, parentVersionId)
                        .eq(RightHandSkillRelation::getDelFlag, NORMAL)
                        .orderByAsc(RightHandSkillRelation::getId));
        if (relations.isEmpty()) {
            return List.of();
        }
        Set<Long> skillIds =
                relations.stream().map(RightHandSkillRelation::getChildSkillId).collect(Collectors.toSet());
        Set<Long> versionIds = relations.stream()
                .map(RightHandSkillRelation::getChildVersionId)
                .collect(Collectors.toSet());
        Map<Long, RightHandSkill> skills = skillMapper
                .selectList(Wrappers.<RightHandSkill>lambdaQuery()
                        .select(RightHandSkill::getId, RightHandSkill::getSkillCode)
                        .in(RightHandSkill::getId, skillIds))
                .stream()
                .collect(Collectors.toMap(RightHandSkill::getId, Function.identity()));
        Map<Long, RightHandSkillVersion> versions = versionMapper
                .selectList(Wrappers.<RightHandSkillVersion>lambdaQuery()
                        .select(RightHandSkillVersion::getId, RightHandSkillVersion::getVersionCode)
                        .in(RightHandSkillVersion::getId, versionIds))
                .stream()
                .collect(Collectors.toMap(RightHandSkillVersion::getId, Function.identity()));
        return relations.stream()
                .map(relation -> {
                    SkillPackageAdminVO.RelationItem item = new SkillPackageAdminVO.RelationItem();
                    item.setId(relation.getId());
                    item.setRelationKey(relation.getRelationKey());
                    item.setChildSkillId(relation.getChildSkillId());
                    item.setChildVersionId(relation.getChildVersionId());
                    item.setRequiredFlag(relation.getRequiredFlag());
                    RightHandSkill child = skills.get(relation.getChildSkillId());
                    RightHandSkillVersion childVersion = versions.get(relation.getChildVersionId());
                    item.setChildSkillCode(child == null ? null : child.getSkillCode());
                    item.setChildVersionCode(childVersion == null ? null : childVersion.getVersionCode());
                    return item;
                })
                .toList();
    }

    private DraftDocument seedDocument(RightHandSkill skill, RightHandSkillVersion version) {
        String skillMarkdown =
                packageResourceLoader.readVerifiedDraftUpgradeSkillMarkdown(skill.getSkillCode(), version);
        DraftDocument document = new DraftDocument();
        document.setBaseVersionId(version.getId());
        document.setSkillId(version.getSkillId());
        SkillModelConfiguration modelConfig = SkillModelConfiguration.from(version);
        document.setModelCode(modelConfig.defaultModelCode());
        document.setDefaultModelCode(modelConfig.defaultModelCode());
        document.setModelConfigJson(version.getModelConfigJson());
        document.setSelectableModelCodes(new ArrayList<>(modelConfig.selectableModelCodes()));
        document.setSystemPrompt(version.getSystemPrompt());
        document.setInputSchemaJson(version.getInputSchemaJson());
        document.setOutputSchemaJson(version.getOutputSchemaJson());
        document.setDefinitionJson(version.getDefinitionJson());
        document.setMaxOutputTokens(version.getMaxOutputTokens());
        document.setContextWindowTokens(version.getContextWindowTokens());
        document.setSafetyMarginTokens(version.getSafetyMarginTokens());
        List<RightHandSkillResource> resources = selectPublishedResources(version);
        document.setSkillMarkdown(skillMarkdown == null ? defaultSkillMarkdown(skill) : skillMarkdown);
        Set<String> editableResourcePaths = new HashSet<>();
        document.setResources(resources.stream()
                .filter(resource -> !SKILL_DOCUMENT_KEY.equals(resource.getResourceKey()))
                .map(resource -> {
                    SkillPackageAdminRequests.ResourceItem item = new SkillPackageAdminRequests.ResourceItem();
                    item.setResourceKey(resource.getResourceKey());
                    String filePath = editableResourcePath(resource);
                    requireUniqueEditableResourcePath(editableResourcePaths, filePath);
                    item.setFilePath(filePath);
                    item.setResourceType(resource.getResourceType());
                    item.setMimeType(resource.getMimeType());
                    item.setContent(
                            packageResourceLoader.readPublishedResource(skill.getSkillCode(), version, resource));
                    item.setRouteJson(resource.getRouteJson());
                    return item;
                })
                .toList());
        document.setRelations(loadRelationItems(version.getId()).stream()
                .map(source -> {
                    SkillPackageAdminRequests.RelationItem item = new SkillPackageAdminRequests.RelationItem();
                    item.setRelationKey(source.getRelationKey());
                    item.setChildSkillId(source.getChildSkillId());
                    item.setChildVersionId(source.getChildVersionId());
                    item.setRequiredFlag(source.getRequiredFlag());
                    return item;
                })
                .toList());
        return document;
    }

    private DraftDocument seedIdentityDocument(RightHandSkill skill) {
        DraftDocument document = new DraftDocument();
        document.setBaseVersionId(null);
        document.setSkillId(skill.getId());
        document.setModelCode(skill.getModelCode());
        document.setDefaultModelCode(skill.getModelCode());
        document.setSelectableModelCodes(
                StrUtil.isBlank(skill.getModelCode())
                        ? new ArrayList<>()
                        : new ArrayList<>(List.of(skill.getModelCode())));
        document.setSystemPrompt(skill.getSystemPrompt());
        document.setSkillMarkdown(defaultSkillMarkdown(skill));
        document.setInputSchemaJson(skill.getInputSchemaJson());
        document.setOutputSchemaJson(skill.getOutputSchemaJson());
        document.setDefinitionJson(StrUtil.blankToDefault(skill.getDefinitionJson(), "{}"));
        document.setMaxOutputTokens(skill.getMaxOutputTokens());
        document.setContextWindowTokens(skill.getContextWindowTokens());
        document.setSafetyMarginTokens(skill.getSafetyMarginTokens());
        return document;
    }

    private SkillPackageAdminVO.DraftDetail toDraftDetail(
            RightHandSkill skill, RightHandSkillDraft draft, DraftDocument document) {
        SkillPackageAdminVO.DraftDetail result = new SkillPackageAdminVO.DraftDetail();
        copyPayload(document, result);
        result.setDraftId(draft == null ? null : draft.getId());
        result.setBaseVersionId(document.getBaseVersionId());
        result.setBaseVersionCode(versionCode(document.getBaseVersionId()));
        result.setSkillCode(skill.getSkillCode());
        result.setExecutorType(skill.getExecutorType());
        result.setInvocationScope(skill.getInvocationScope());
        result.setDraftDigest(draft == null ? SecureUtil.sha256(canonicalDraftJson(document)) : draft.getDraftDigest());
        result.setUpdateTime(draft == null ? null : draft.getUpdateTime());
        return result;
    }

    private String versionCode(Long versionId) {
        if (versionId == null) {
            return null;
        }
        RightHandSkillVersion version = versionMapper
                .selectList(Wrappers.<RightHandSkillVersion>lambdaQuery()
                        .select(RightHandSkillVersion::getId, RightHandSkillVersion::getVersionCode)
                        .eq(RightHandSkillVersion::getId, versionId)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        return version == null ? null : version.getVersionCode();
    }

    private DraftDocument document(SkillPackageAdminRequests.PackagePayload source, Long baseVersionId) {
        DraftDocument result = new DraftDocument();
        result.setBaseVersionId(baseVersionId);
        copyPayload(source, result);
        result.setResources(new ArrayList<>(safeResources(source.getResources())));
        result.setRelations(new ArrayList<>(safeRelations(source.getRelations())));
        return result;
    }

    private void copyPayload(
            SkillPackageAdminRequests.PackagePayload source, SkillPackageAdminRequests.PackagePayload target) {
        target.setSkillId(source.getSkillId());
        target.setBaseVersionId(source.getBaseVersionId());
        target.setModelCode(source.getModelCode());
        target.setDefaultModelCode(source.getDefaultModelCode());
        target.setModelConfigJson(source.getModelConfigJson());
        target.setSelectableModelCodes(new ArrayList<>(
                source.getSelectableModelCodes() == null ? List.of() : source.getSelectableModelCodes()));
        target.setSystemPrompt(source.getSystemPrompt());
        target.setSkillMarkdown(source.getSkillMarkdown());
        target.setInputSchemaJson(source.getInputSchemaJson());
        target.setOutputSchemaJson(source.getOutputSchemaJson());
        target.setDefinitionJson(source.getDefinitionJson());
        target.setMaxOutputTokens(source.getMaxOutputTokens());
        target.setContextWindowTokens(source.getContextWindowTokens());
        target.setSafetyMarginTokens(source.getSafetyMarginTokens());
        target.setResources(new ArrayList<>(safeResources(source.getResources())));
        target.setRelations(new ArrayList<>(safeRelations(source.getRelations())));
    }

    private String canonicalDraftJson(DraftDocument document) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("schemaVersion", 2);
        value.put("baseVersionId", document.getBaseVersionId());
        value.put("skillId", document.getSkillId());
        value.put("modelCode", document.getModelCode());
        value.put("defaultModelCode", document.getDefaultModelCode());
        value.put("modelConfigJson", document.getModelConfigJson());
        value.put("selectableModelCodes", document.getSelectableModelCodes());
        value.put("systemPrompt", document.getSystemPrompt());
        value.put("skillMarkdown", document.getSkillMarkdown());
        value.put("inputSchemaJson", document.getInputSchemaJson());
        value.put("outputSchemaJson", document.getOutputSchemaJson());
        value.put("definitionJson", document.getDefinitionJson());
        value.put("maxOutputTokens", document.getMaxOutputTokens());
        value.put("contextWindowTokens", document.getContextWindowTokens());
        value.put("safetyMarginTokens", document.getSafetyMarginTokens());
        value.put(
                "resources",
                safeResources(document.getResources()).stream()
                        .map(item -> {
                            Map<String, Object> resource = new LinkedHashMap<>();
                            if (item == null) {
                                resource.put("invalid", true);
                                return resource;
                            }
                            resource.put("resourceKey", item.getResourceKey());
                            resource.put("filePath", normalizedResourcePath(item));
                            resource.put("resourceType", item.getResourceType());
                            resource.put("mimeType", item.getMimeType());
                            resource.put("content", item.getContent());
                            resource.put("routeJson", item.getRouteJson());
                            return resource;
                        })
                        .toList());
        value.put(
                "relations",
                safeRelations(document.getRelations()).stream()
                        .sorted(Comparator.comparing(
                                item -> item == null ? null : item.getRelationKey(),
                                Comparator.nullsFirst(String::compareTo)))
                        .map(item -> {
                            Map<String, Object> relation = new LinkedHashMap<>();
                            if (item == null) {
                                relation.put("invalid", true);
                                return relation;
                            }
                            relation.put("relationKey", item.getRelationKey());
                            relation.put("childSkillId", item.getChildSkillId());
                            relation.put("childVersionId", item.getChildVersionId());
                            relation.put("requiredFlag", item.getRequiredFlag());
                            return relation;
                        })
                        .toList());
        return JSON.toJSONString(value);
    }

    private DraftDocument parseDraft(RightHandSkillDraft draft) {
        try {
            String storedJson = draft.getDraftJson();
            DraftDocument result = JSON.parseObject(storedJson, DraftDocument.class);
            boolean storedDigestMatches = Objects.equals(SecureUtil.sha256(storedJson), draft.getDraftDigest());
            boolean currentCanonicalMatches = result != null
                    && Objects.equals(SecureUtil.sha256(canonicalDraftJson(result)), draft.getDraftDigest());
            if (result == null || (!storedDigestMatches && !currentCanonicalMatches)) {
                throw new IllegalArgumentException();
            }
            if (result.getSkillId() != null && !Objects.equals(result.getSkillId(), draft.getSkillId())) {
                throw new IllegalArgumentException();
            }
            if (result.getSkillId() == null) {
                result.setSkillId(draft.getSkillId());
            }
            return result;
        } catch (RuntimeException error) {
            log.error(
                    Messages.get(
                            "log.application_core.skill.service.impl.skill_package_admin_service_impl.37",
                            draft.getId()),
                    error);
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.43"));
        }
    }

    private RightHandSkill requireSkill(Long skillId) {
        RightHandSkill skill = skillMapper
                .selectList(Wrappers.<RightHandSkill>lambdaQuery()
                        .eq(RightHandSkill::getId, skillId)
                        .eq(RightHandSkill::getDelFlag, NORMAL)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (skill == null || SkillRuntimeCapabilities.RETIRED_SCREENPLAY_CHAT.equals(skill.getSkillCode())) {
            log.warn(Messages.get(
                    "log.application_core.skill.service.impl.skill_package_admin_service_impl.38", skillId));
            throw new ServiceException(
                    Messages.get("error.application_core.businessgroup.service.business_group_service.8"));
        }
        return skill;
    }

    private RightHandSkill requireSkillLight(Long skillId) {
        RightHandSkill skill = skillMapper
                .selectList(Wrappers.<RightHandSkill>lambdaQuery()
                        .select(
                                RightHandSkill::getId,
                                RightHandSkill::getSkillCode,
                                RightHandSkill::getName,
                                RightHandSkill::getInvocationScope,
                                RightHandSkill::getCurrentVersionId,
                                RightHandSkill::getStatus,
                                RightHandSkill::getDelFlag)
                        .eq(RightHandSkill::getId, skillId)
                        .eq(RightHandSkill::getDelFlag, NORMAL)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (skill == null || SkillRuntimeCapabilities.RETIRED_SCREENPLAY_CHAT.equals(skill.getSkillCode())) {
            log.warn(Messages.get(
                    "log.application_core.skill.service.impl.skill_package_admin_service_impl.38", skillId));
            throw new ServiceException(
                    Messages.get("error.application_core.businessgroup.service.business_group_service.8"));
        }
        return skill;
    }

    private RightHandSkillVersion requireVersion(Long versionId) {
        RightHandSkillVersion version = versionMapper
                .selectList(Wrappers.<RightHandSkillVersion>lambdaQuery()
                        .eq(RightHandSkillVersion::getId, versionId)
                        .eq(RightHandSkillVersion::getDelFlag, NORMAL)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (version == null) {
            log.warn(Messages.get(
                    "log.application_core.skill.service.impl.skill_package_admin_service_impl.39", versionId));
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.44"));
        }
        return version;
    }

    private RightHandSkillVersion requireCurrentVersion(RightHandSkill skill) {
        if (skill.getCurrentVersionId() == null) {
            log.warn(Messages.get(
                    "log.application_core.skill.service.impl.skill_package_admin_service_impl.40", skill.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.45"));
        }
        RightHandSkillVersion version = versionMapper
                .selectList(Wrappers.<RightHandSkillVersion>lambdaQuery()
                        .eq(RightHandSkillVersion::getId, skill.getCurrentVersionId())
                        .eq(RightHandSkillVersion::getSkillId, skill.getId())
                        .eq(RightHandSkillVersion::getDelFlag, NORMAL)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (version == null) {
            log.warn(Messages.get(
                    "log.application_core.skill.service.impl.skill_package_admin_service_impl.41",
                    skill.getId(),
                    skill.getCurrentVersionId()));
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_package_admin_service_impl.45"));
        }
        return version;
    }

    private boolean baseVersionValid(RightHandSkill skill, Long versionId) {
        if (versionId == null) {
            return skill.getCurrentVersionId() == null;
        }
        return versionMapper.selectCount(Wrappers.<RightHandSkillVersion>lambdaQuery()
                        .eq(RightHandSkillVersion::getId, versionId)
                        .eq(RightHandSkillVersion::getSkillId, skill.getId())
                        .eq(RightHandSkillVersion::getDelFlag, NORMAL))
                == 1;
    }

    private SkillPackageAdminVO.VersionSummary toSummary(RightHandSkillVersion version, Long currentVersionId) {
        SkillPackageAdminVO.VersionSummary result = new SkillPackageAdminVO.VersionSummary();
        result.setId(version.getId());
        result.setSkillId(version.getSkillId());
        result.setVersionCode(version.getVersionCode());
        result.setPublishStatus(version.getPublishStatus());
        result.setPackageDigest(version.getPackageDigest());
        result.setStatus(version.getStatus());
        result.setCurrent(Objects.equals(currentVersionId, version.getId()));
        result.setCreateBy(version.getCreateBy());
        result.setCreateTime(version.getCreateTime());
        return result;
    }

    private SkillModelConfiguration normalizeModelConfiguration(SkillPackageAdminRequests.PackagePayload payload) {
        JSONObject original = parseModelConfig(payload.getModelConfigJson());
        String defaultCode = StrUtil.blankToDefault(
                StrUtil.trim(payload.getDefaultModelCode()),
                StrUtil.blankToDefault(
                        StrUtil.trim(payload.getModelCode()),
                        original == null ? null : original.getString("defaultModelCode")));
        List<String> candidates = payload.getSelectableModelCodes();
        if ((candidates == null || candidates.isEmpty())
                && original != null
                && original.getJSONArray("selectableModelCodes") != null) {
            candidates = original.getJSONArray("selectableModelCodes").toJavaList(String.class);
        }
        SkillModelConfiguration config = SkillModelConfiguration.normalized(defaultCode, candidates, true);
        payload.setDefaultModelCode(config.defaultModelCode());
        payload.setSelectableModelCodes(new ArrayList<>(config.selectableModelCodes()));
        payload.setModelCode(config.defaultModelCode());
        return config;
    }

    private String preservedModelConfigJson(
            SkillPackageAdminRequests.PackagePayload payload, SkillModelConfiguration normalized) {
        String originalText = payload.getModelConfigJson();
        JSONObject original = parseModelConfig(originalText);
        if (original == null) return normalized.toJson();
        SkillModelConfiguration originalProjection = SkillModelConfiguration.normalized(
                original.getString("defaultModelCode"),
                original.getJSONArray("selectableModelCodes") == null
                        ? List.of()
                        : original.getJSONArray("selectableModelCodes").toJavaList(String.class),
                true);
        if (Objects.equals(originalProjection, normalized)) return originalText;
        original.put("defaultModelCode", normalized.defaultModelCode());
        original.put("selectableModelCodes", normalized.selectableModelCodes());
        return original.toJSONString();
    }

    private JSONObject parseModelConfig(String text) {
        if (StrUtil.isBlank(text)) return null;
        try {
            return JSON.parseObject(text);
        } catch (RuntimeException error) {
            return null;
        }
    }

    private String compactObject(String text) {
        return JSON.toJSONString(JSON.parseObject(text));
    }

    private void validatePublication(RightHandSkill skill) {
        if (!"PUBLIC".equals(skill.getVisibility())) {
            return;
        }
        if ("USER".equals(skill.getOwnerType())
                && !Boolean.parseBoolean(
                        StrUtil.blankToDefault(sysConfigService.selectConfigByKey(PUBLICATION_CONFIG_KEY), "false"))) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_admin_service_impl.9"));
        }
        if (!skillCoverPolicy.validUploadedCover(skill)) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_admin_service_impl.5"));
        }
    }

    private static String normalizedResourcePath(SkillPackageAdminRequests.ResourceItem item) {
        if (item == null) return "";
        if (StrUtil.isNotBlank(item.getFilePath())) return StrUtil.trim(item.getFilePath());
        return defaultReferencePath(item.getResourceKey());
    }

    private static boolean safeReferencePath(String path) {
        if (StrUtil.isBlank(path) || !path.startsWith("references/") || path.contains("\\")) return false;
        String[] segments = path.split("/", -1);
        for (String segment : segments) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) return false;
        }
        return path.length() <= 192 && path.chars().noneMatch(value -> value < 0x20 || value == 0x7f);
    }

    private static String relativeObjectPath(String objectKey) {
        if (StrUtil.isBlank(objectKey)) return null;
        int reference = objectKey.indexOf("references/");
        if (reference >= 0) return objectKey.substring(reference);
        if (objectKey.endsWith("/SKILL.md")) return "SKILL.md";
        return null;
    }

    private static String editableResourcePath(RightHandSkillResource resource) {
        String path = relativeObjectPath(resource.getObjectKey());
        if (StrUtil.isBlank(path)) {
            path = defaultReferencePath(resource.getResourceKey());
        }
        if (!safeReferencePath(path)) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_disk_mirror.3"));
        }
        return path;
    }

    private static String defaultReferencePath(String resourceKey) {
        String key = StrUtil.trim(resourceKey);
        if (StrUtil.isBlank(key)) return "";
        return "references/" + key + (key != null && key.contains(".") ? "" : ".md");
    }

    private static void requireUniqueEditableResourcePath(Set<String> paths, String path) {
        if (!paths.add(path)) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.20"));
        }
    }

    private static String ownerPartition(RightHandSkill skill) {
        return "USER".equals(skill.getOwnerType()) ? String.valueOf(skill.getOwnerUserId()) : "platform";
    }

    private static String defaultSkillMarkdown(RightHandSkill skill) {
        StringBuilder markdown = new StringBuilder("# ").append(skill.getName()).append("\n\n");
        if (StrUtil.isNotBlank(skill.getDescription()))
            markdown.append(skill.getDescription()).append("\n");
        return markdown.toString();
    }

    private void issue(List<SkillPackageAdminVO.ValidationIssue> target, String field, String message) {
        target.add(new SkillPackageAdminVO.ValidationIssue(field, message));
    }

    private List<SkillPackageAdminRequests.ResourceItem> safeResources(
            List<SkillPackageAdminRequests.ResourceItem> resources) {
        return resources == null ? List.of() : resources;
    }

    private List<SkillPackageAdminRequests.RelationItem> safeRelations(
            List<SkillPackageAdminRequests.RelationItem> relations) {
        return relations == null ? List.of() : relations;
    }

    private String operator(Long operatorId, String operatorName) {
        return StrUtil.blankToDefault(operatorName, String.valueOf(operatorId));
    }

    private String activeDraftKey(Long operatorId, Long skillId) {
        return operatorId + ":" + skillId;
    }

    private String value(String source) {
        return source == null ? "" : source;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    private static class DraftDocument extends SkillPackageAdminRequests.PackagePayload {
        private Integer schemaVersion = 2;
    }

    private record PublishedCoordinate(Long skillId, Long versionId) {}
}
