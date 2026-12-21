package cn.tolim.righthand.application.core.skill.service;

import cn.tolim.righthand.application.core.skill.domain.RightHandSkill;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillRelation;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillVersion;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillRelationMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class SkillRuntimeEntrypointReadinessService {
    private static final String NORMAL = "0";
    private static final String ENTRYPOINT = SkillRuntimeCapabilities.SCOPE_ENTRYPOINT;
    private static final String INTERNAL = "INTERNAL";
    private static final String PUBLIC = SkillRuntimeCapabilities.VISIBILITY_PUBLIC;
    private static final String PRIVATE = "PRIVATE";
    private static final String PLATFORM = SkillRuntimeCapabilities.OWNER_PLATFORM;
    private static final String USER = "USER";
    private static final String CHILD = "CHILD";
    private static final String ORCHESTRATOR = "ORCHESTRATOR";
    private static final String PROMPT = "PROMPT";
    private static final String PUBLISHED = "PUBLISHED";
    private static final Map<String, Set<String>> REQUIRED_CHILDREN =
            Map.of(SkillRuntimeCapabilities.SCREENPLAY, Set.of("screenplay_write", "screenplay_review"));

    private final RightHandSkillMapper skillMapper;
    private final RightHandSkillRelationMapper relationMapper;
    private final SkillModelService skillModelService;
    private final SkillPackageResourceLoader packageResourceLoader;

    public Map<Long, ReadyEntrypoint> findReady(List<RightHandSkill> identities) {
        try {
            return resolve(identities);
        } catch (RuntimeException error) {
            log.error(
                    Messages.get(
                            "log.application_core.skill.service.skill_runtime_entrypoint_readiness_service.1",
                            identities == null ? 0 : identities.size(),
                            error.getClass().getSimpleName()),
                    error);
            return Map.of();
        }
    }

    public ReadyEntrypoint requireReady(RightHandSkill identity) {
        Map<Long, ReadyEntrypoint> ready = resolve(List.of(identity));
        ReadyEntrypoint result = ready.get(identity.getId());
        if (result == null) {
            log.warn(Messages.get(
                    "log.application_core.skill.service.skill_runtime_entrypoint_readiness_service.2",
                    identity.getId(),
                    identity.getSkillCode()));
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_runtime_entrypoint_readiness_service.1"));
        }
        return result;
    }

    public ReadyEntrypoint requireReady(RightHandSkill identity, Long expectedVersionId, String expectedPackageDigest) {
        if (identity == null
                || expectedVersionId == null
                || expectedVersionId <= 0
                || expectedPackageDigest == null
                || !expectedPackageDigest.matches("[0-9a-f]{64}")) {
            throw new ServiceException("Skill fixed version identity is invalid");
        }
        RightHandSkill pinned = new RightHandSkill();
        pinned.setId(identity.getId());
        pinned.setSkillCode(identity.getSkillCode());
        pinned.setOwnerType(identity.getOwnerType());
        pinned.setVisibility(identity.getVisibility());
        pinned.setInvocationScope(identity.getInvocationScope());
        pinned.setStatus(identity.getStatus());
        pinned.setDelFlag(identity.getDelFlag());
        pinned.setCurrentVersionId(expectedVersionId);
        ReadyEntrypoint result = resolve(List.of(pinned)).get(identity.getId());
        if (result == null
                || !expectedVersionId.equals(result.rootVersion().getId())
                || !expectedPackageDigest.equals(result.rootVersion().getPackageDigest())) {
            throw new ServiceException("Skill fixed version is unavailable");
        }
        return result;
    }

    public boolean isPublicPlatformPackageVersionReady(RightHandSkill identity, RightHandSkillVersion version) {
        if (identity == null
                || version == null
                || !PLATFORM.equals(identity.getOwnerType())
                || !PUBLIC.equals(identity.getVisibility())
                || !NORMAL.equals(identity.getDelFlag())
                || !Objects.equals(version.getSkillId(), identity.getId())
                || !PUBLIC.equals(version.getVisibility())
                || !PUBLISHED.equals(version.getPublishStatus())
                || !PROMPT.equals(version.getExecutorType())
                || !NORMAL.equals(version.getStatus())
                || !NORMAL.equals(version.getDelFlag())
                || !validDigest(version.getPackageDigest())
                || !skillModelService.hasActiveCandidate(version)) {
            return false;
        }
        try {
            packageResourceLoader.verifyVersion(identity.getSkillCode(), version);
            return true;
        } catch (RuntimeException error) {
            log.warn(Messages.get(
                    "log.application_core.skill.service.skill_runtime_entrypoint_readiness_service.3",
                    identity.getId(),
                    version.getId(),
                    error.getClass().getSimpleName()));
            return false;
        }
    }

    public ReadyEntrypoint requireReadyMethod(
            RightHandSkill identity, Long expectedVersionId, String expectedPackageDigest) {
        return requireReadyMethod(identity, expectedVersionId, expectedPackageDigest, null, false);
    }

    public ReadyEntrypoint requireReadyMethod(
            RightHandSkill identity, Long expectedVersionId, Long requesterUserId, boolean admittedRun) {
        if (identity == null || expectedVersionId == null) {
            throw new ServiceException("Assistant Skill fixed method identity is invalid");
        }
        SkillPackageResourceLoader.AuthorizedPackage authorized =
                loadAuthorizedMethodVersion(identity, expectedVersionId, requesterUserId, admittedRun);
        return validateReadyMethod(
                identity,
                expectedVersionId,
                authorized.version().getPackageDigest(),
                requesterUserId,
                admittedRun,
                authorized);
    }

    public ReadyEntrypoint requireReadyMethod(
            RightHandSkill identity,
            Long expectedVersionId,
            String expectedPackageDigest,
            Long requesterUserId,
            boolean admittedRun) {
        if (identity == null
                || expectedVersionId == null
                || expectedVersionId <= 0
                || expectedPackageDigest == null
                || !expectedPackageDigest.matches("[0-9a-f]{64}")) {
            throw new ServiceException("Assistant Skill fixed method identity is invalid");
        }
        SkillPackageResourceLoader.AuthorizedPackage authorized =
                loadAuthorizedMethodVersion(identity, expectedVersionId, requesterUserId, admittedRun);
        return validateReadyMethod(
                identity, expectedVersionId, expectedPackageDigest, requesterUserId, admittedRun, authorized);
    }

    private ReadyEntrypoint validateReadyMethod(
            RightHandSkill identity,
            Long expectedVersionId,
            String expectedPackageDigest,
            Long requesterUserId,
            boolean admittedRun,
            SkillPackageResourceLoader.AuthorizedPackage authorized) {
        if (expectedVersionId == null
                || expectedVersionId <= 0
                || expectedPackageDigest == null
                || !expectedPackageDigest.matches("[0-9a-f]{64}")) {
            throw new ServiceException("Assistant Skill fixed method identity is invalid");
        }
        RightHandSkill authorizedIdentity = authorized.skill();
        RightHandSkillVersion version = authorized.version();
        Long relationCount = version == null
                ? 0L
                : relationMapper.selectCount(Wrappers.<RightHandSkillRelation>lambdaQuery()
                        .eq(RightHandSkillRelation::getParentVersionId, expectedVersionId)
                        .eq(RightHandSkillRelation::getDelFlag, NORMAL));
        boolean fixedPlatformMethod = !admittedRun
                && Objects.equals(authorizedIdentity.getOwnerType(), PLATFORM)
                && Objects.equals(authorizedIdentity.getVisibility(), PUBLIC)
                && Objects.equals(version.getVisibility(), PUBLIC)
                && Objects.equals(version.getPublishStatus(), PUBLISHED)
                && Objects.equals(version.getInvocationScope(), INTERNAL);
        boolean platformEntrypoint = !admittedRun
                && Objects.equals(authorizedIdentity.getOwnerType(), PLATFORM)
                && Objects.equals(authorizedIdentity.getVisibility(), PUBLIC)
                && Objects.equals(version.getVisibility(), PUBLIC)
                && Objects.equals(version.getPublishStatus(), PUBLISHED)
                && Objects.equals(version.getInvocationScope(), ENTRYPOINT);
        boolean authorizedUserEntrypoint = !admittedRun
                && Objects.equals(authorizedIdentity.getOwnerType(), USER)
                && Set.of(PUBLIC, PRIVATE).contains(authorizedIdentity.getVisibility())
                && Objects.equals(authorizedIdentity.getInvocationScope(), ENTRYPOINT)
                && Set.of(PUBLIC, PRIVATE).contains(version.getVisibility())
                && Objects.equals(version.getInvocationScope(), ENTRYPOINT)
                && (PUBLIC.equals(authorizedIdentity.getVisibility())
                        || Objects.equals(authorizedIdentity.getOwnerUserId(), requesterUserId));
        boolean admittedFixedMethod = admittedRun && Set.of(PLATFORM, USER).contains(authorizedIdentity.getOwnerType());
        boolean ready = Objects.equals(identity.getId(), authorizedIdentity.getId())
                && Objects.equals(identity.getSkillCode(), authorizedIdentity.getSkillCode())
                && (fixedPlatformMethod || platformEntrypoint || authorizedUserEntrypoint || admittedFixedMethod)
                && (admittedRun
                        || (Objects.equals(authorizedIdentity.getStatus(), NORMAL)
                                && Objects.equals(authorizedIdentity.getDelFlag(), NORMAL)))
                && version != null
                && Objects.equals(version.getSkillId(), identity.getId())
                && Objects.equals(version.getExecutorType(), PROMPT)
                && (!admittedRun || "TEXT".equalsIgnoreCase(SkillModelService.outputKind(version)))
                && (PRIVATE.equals(version.getPublishStatus()) || PUBLISHED.equals(version.getPublishStatus()))
                && Objects.equals(version.getPackageDigest(), expectedPackageDigest)
                && validDigest(version.getPackageDigest())
                && (admittedRun
                        || (Objects.equals(version.getStatus(), NORMAL)
                                && Objects.equals(version.getDelFlag(), NORMAL)))
                && relationCount == 0L
                && SkillModelConfiguration.from(version).isValid();
        if (!ready) {
            throw new ServiceException("Assistant Skill fixed method is unavailable");
        }
        if (!admittedRun && "TEXT".equalsIgnoreCase(SkillModelService.outputKind(version))) {
            try {
                SkillMethodInputContract.objectParameters(version.getInputSchemaJson());
            } catch (RuntimeException invalid) {
                throw new ServiceException(Messages.get(
                        "error.application_core.skill.service.skill_runtime_entrypoint_readiness_service.2"));
            }
            try {
                SkillMethodOutputContract.structured(version.getDefinitionJson(), version.getOutputSchemaJson());
            } catch (RuntimeException invalid) {
                throw new ServiceException(Messages.get(
                        "error.application_core.skill.service.skill_runtime_entrypoint_readiness_service.3"));
            }
        }
        return new ReadyEntrypoint(version, Map.of());
    }

    private SkillPackageResourceLoader.AuthorizedPackage loadAuthorizedMethodVersion(
            RightHandSkill identity, Long expectedVersionId, Long requesterUserId, boolean admittedRun) {
        if (admittedRun || !PLATFORM.equals(identity.getOwnerType())) {
            return packageResourceLoader.loadAuthorizedVersion(
                    identity.getSkillCode(), expectedVersionId, requesterUserId, admittedRun);
        }
        return packageResourceLoader.loadAuthorizedFixedPublicPlatformVersion(
                identity.getSkillCode(), expectedVersionId);
    }

    private Map<Long, ReadyEntrypoint> resolve(List<RightHandSkill> identities) {
        if (identities == null || identities.isEmpty()) {
            return Map.of();
        }
        List<RightHandSkill> candidates =
                identities.stream().filter(this::validRootIdentity).toList();
        if (candidates.isEmpty()) {
            return Map.of();
        }
        Set<Long> rootVersionIds = candidates.stream()
                .map(RightHandSkill::getCurrentVersionId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, RightHandSkillVersion> rootVersions = loadVersions(rootVersionIds);
        Set<Long> validRootVersionIds = candidates.stream()
                .filter(identity -> validRootVersion(identity, rootVersions.get(identity.getCurrentVersionId())))
                .map(RightHandSkill::getCurrentVersionId)
                .collect(Collectors.toSet());
        if (validRootVersionIds.isEmpty()) {
            return Map.of();
        }

        List<RightHandSkillRelation> relations =
                relationMapper.selectList(Wrappers.<RightHandSkillRelation>lambdaQuery()
                        .in(RightHandSkillRelation::getParentVersionId, validRootVersionIds)
                        .eq(RightHandSkillRelation::getRelationType, CHILD)
                        .eq(RightHandSkillRelation::getDelFlag, NORMAL)
                        .orderByAsc(RightHandSkillRelation::getParentVersionId)
                        .orderByAsc(RightHandSkillRelation::getId));
        Map<Long, List<RightHandSkillRelation>> relationsByRoot =
                relations.stream().collect(Collectors.groupingBy(RightHandSkillRelation::getParentVersionId));
        Set<Long> childSkillIds =
                relations.stream().map(RightHandSkillRelation::getChildSkillId).collect(Collectors.toSet());
        Set<Long> childVersionIds = relations.stream()
                .map(RightHandSkillRelation::getChildVersionId)
                .collect(Collectors.toSet());
        Map<Long, RightHandSkill> children = childSkillIds.isEmpty()
                ? Map.of()
                : skillMapper
                        .selectList(Wrappers.<RightHandSkill>lambdaQuery()
                                .select(
                                        RightHandSkill::getId,
                                        RightHandSkill::getSkillCode,
                                        RightHandSkill::getOwnerType,
                                        RightHandSkill::getVisibility,
                                        RightHandSkill::getInvocationScope,
                                        RightHandSkill::getStatus,
                                        RightHandSkill::getDelFlag)
                                .in(RightHandSkill::getId, childSkillIds))
                        .stream()
                        .collect(Collectors.toMap(RightHandSkill::getId, Function.identity()));
        Map<Long, RightHandSkillVersion> childVersions = loadVersions(childVersionIds);

        Set<String> modelCodes = rootVersions.values().stream()
                .flatMap(version -> SkillModelConfiguration.from(version).selectableModelCodes().stream())
                .collect(Collectors.toSet());
        Set<String> availableModels = skillModelService.activeModels(modelCodes).keySet();

        Map<Long, ReadyEntrypoint> result = new LinkedHashMap<>();
        for (RightHandSkill identity : candidates) {
            RightHandSkillVersion rootVersion = rootVersions.get(identity.getCurrentVersionId());
            SkillModelConfiguration modelConfig = SkillModelConfiguration.from(rootVersion);
            if (!validRootVersion(identity, rootVersion)
                    || modelConfig.selectableModelCodes().stream().noneMatch(availableModels::contains)) {
                continue;
            }
            Map<String, ReadyChild> readyChildren = resolveRequiredChildren(
                    identity.getSkillCode(),
                    relationsByRoot.getOrDefault(rootVersion.getId(), List.of()),
                    children,
                    childVersions);
            if (readyChildren == null) {
                continue;
            }
            Map<String, RightHandSkillVersion> packages = new LinkedHashMap<>();
            packages.put(identity.getSkillCode(), rootVersion);
            readyChildren.forEach((code, child) -> packages.put(code, child.version()));
            try {
                packageResourceLoader.verifyVersionsCached(packages);
                result.put(identity.getId(), new ReadyEntrypoint(rootVersion, Map.copyOf(readyChildren)));
            } catch (RuntimeException error) {
                log.error(
                        Messages.get(
                                "log.application_core.skill.service.skill_runtime_entrypoint_readiness_service.4",
                                identity.getId(),
                                identity.getSkillCode(),
                                error.getClass().getSimpleName()),
                        error);
            }
        }
        return Map.copyOf(result);
    }

    private Map<String, ReadyChild> resolveRequiredChildren(
            String rootCode,
            List<RightHandSkillRelation> relations,
            Map<Long, RightHandSkill> children,
            Map<Long, RightHandSkillVersion> childVersions) {
        Set<String> requiredCodes = REQUIRED_CHILDREN.get(rootCode);
        if (requiredCodes == null) {
            return null;
        }
        Map<String, RightHandSkillRelation> byKey = relations.stream()
                .filter(relation -> requiredCodes.contains(relation.getRelationKey()))
                .collect(Collectors.toMap(
                        RightHandSkillRelation::getRelationKey, Function.identity(), (left, right) -> left));
        Map<String, ReadyChild> result = new LinkedHashMap<>();
        for (String childCode : requiredCodes) {
            RightHandSkillRelation relation = byKey.get(childCode);
            RightHandSkill child = relation == null ? null : children.get(relation.getChildSkillId());
            RightHandSkillVersion version = relation == null ? null : childVersions.get(relation.getChildVersionId());
            if (relation == null
                    || !Boolean.TRUE.equals(relation.getRequiredFlag())
                    || !validChild(childCode, child, version)) {
                return null;
            }
            result.put(childCode, new ReadyChild(child, version));
        }
        return result;
    }

    private boolean validRootIdentity(RightHandSkill identity) {
        return identity != null
                && identity.getId() != null
                && SkillRuntimeCapabilities.supports(identity.getSkillCode())
                && PLATFORM.equals(identity.getOwnerType())
                && PUBLIC.equals(identity.getVisibility())
                && ENTRYPOINT.equals(identity.getInvocationScope())
                && NORMAL.equals(identity.getStatus())
                && NORMAL.equals(identity.getDelFlag())
                && identity.getCurrentVersionId() != null;
    }

    private boolean validRootVersion(RightHandSkill identity, RightHandSkillVersion version) {
        return version != null
                && Objects.equals(version.getSkillId(), identity.getId())
                && PUBLIC.equals(version.getVisibility())
                && ENTRYPOINT.equals(version.getInvocationScope())
                && PUBLISHED.equals(version.getPublishStatus())
                && ORCHESTRATOR.equals(version.getExecutorType())
                && validDigest(version.getPackageDigest())
                && SkillModelConfiguration.from(version).isValid()
                && NORMAL.equals(version.getStatus())
                && NORMAL.equals(version.getDelFlag());
    }

    private boolean validChild(String childCode, RightHandSkill child, RightHandSkillVersion version) {
        return child != null
                && version != null
                && childCode.equals(child.getSkillCode())
                && PLATFORM.equals(child.getOwnerType())
                && validChildVisibility(child, version)
                && INTERNAL.equals(child.getInvocationScope())
                && NORMAL.equals(child.getStatus())
                && NORMAL.equals(child.getDelFlag())
                && Objects.equals(version.getSkillId(), child.getId())
                && INTERNAL.equals(version.getInvocationScope())
                && PROMPT.equals(version.getExecutorType())
                && validDigest(version.getPackageDigest())
                && NORMAL.equals(version.getStatus())
                && NORMAL.equals(version.getDelFlag());
    }

    private boolean validChildVisibility(RightHandSkill child, RightHandSkillVersion version) {
        if (PRIVATE.equals(version.getVisibility())) {
            return PRIVATE.equals(child.getVisibility()) || PUBLIC.equals(child.getVisibility());
        }
        return PUBLIC.equals(version.getVisibility())
                && PUBLIC.equals(child.getVisibility())
                && "PUBLISHED".equals(version.getPublishStatus());
    }

    private boolean validDigest(String digest) {
        return digest != null && digest.matches("[0-9a-f]{64}");
    }

    private Map<Long, RightHandSkillVersion> loadVersions(Set<Long> versionIds) {
        return packageResourceLoader.loadVersions(versionIds);
    }

    public record ReadyEntrypoint(RightHandSkillVersion rootVersion, Map<String, ReadyChild> children) {}

    public record ReadyChild(RightHandSkill identity, RightHandSkillVersion version) {}
}
