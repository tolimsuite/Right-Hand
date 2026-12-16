package com.righthand.runtime.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class RuntimeViews {
    private RuntimeViews() {
    }

    public record RuntimeAgentView(
            long id,
            String agentCode,
            String name,
            String description,
            String iconUrl,
            String visibility,
            String status,
            long ownerUserId,
            Long currentVersionId,
            Instant deletedAt,
            Instant createdAt,
            Instant updatedAt,
            List<RuntimeAgentVersionView> versions) {
        public RuntimeAgentView {
            versions = List.copyOf(versions);
        }
    }

    public record RuntimeAgentVersionView(
            long id,
            long agentId,
            String version,
            String payloadJson,
            String packageDigest,
            boolean current,
            Instant createdAt,
            List<RuntimeSkillBindingView> skillBindings,
            List<RuntimeToolBindingView> toolBindings) {
        public RuntimeAgentVersionView {
            skillBindings = List.copyOf(skillBindings);
            toolBindings = List.copyOf(toolBindings);
        }
    }

    public record RuntimeSkillBindingView(
            long id, long skillId, long skillVersionId, String skillCode, String packageDigest) {
    }

    public record RuntimeToolBindingView(
            long id, String toolCode, String contractVersion, String schemaDigest) {
    }

    public record RuntimeAgentDraftView(
            Long draftId,
            long agentId,
            Long baseVersionId,
            boolean persisted,
            String digest,
            Instant createdAt,
            Instant updatedAt,
            RuntimeAgentPayload payload) {
    }

    public record RuntimeValidationIssue(String field, String message) {
    }

    public record RuntimeValidationView(boolean valid, List<RuntimeValidationIssue> issues) {
        public RuntimeValidationView {
            issues = List.copyOf(issues);
        }
    }

    public record RuntimeModelOptionView(
            String modelCode,
            String displayName,
            String capability,
            BigDecimal unitCost,
            String providerCode,
            String providerDisplayName,
            String protocol) {
    }

    public record RuntimeToolOptionView(
            String toolCode, String name, String description, String contractVersion, String schemaDigest) {
    }

    public record RuntimeBuiltinSkillView(
            String code,
            String name,
            String description,
            String status,
            Long skillId,
            Long currentVersionId,
            String draftDigest) {
    }

    public record RuntimeBuiltinSkillStatusView(
            List<RuntimeBuiltinSkillView> items, boolean allPrepared) {
        public RuntimeBuiltinSkillStatusView {
            items = List.copyOf(items);
        }
    }

    public record RuntimeModuleBindingView(
            String moduleCode,
            String name,
            Long agentId,
            Long agentVersionId,
            String agentCode,
            String agentVersion,
            long revision,
            Instant updatedAt) {
    }

    public record RuntimeTestGrantView(
            long id,
            long userId,
            long adminUserId,
            String memberType,
            long memberId,
            String draftDigest,
            String status,
            Instant expiresAt,
            Instant createdAt) {
    }

    public record RuntimeRunView(
            long id,
            String memberType,
            long memberId,
            String memberCode,
            long memberVersionId,
            long ownerUserId,
            String modelCode,
            String capabilityCode,
            String clientRequestId,
            String prompt,
            Map<String, String> input,
            String outputText,
            String errorCode,
            String errorMessage,
            String status,
            Long delegatedRunId,
            Long parentRunId,
            Long projectId,
            Long episodeId,
            Long workspaceId,
            Instant createdAt,
            Instant updatedAt,
            Instant completedAt,
            List<String> missingInputs) {
        public RuntimeRunView {
            input = Map.copyOf(input);
            missingInputs = List.copyOf(missingInputs);
        }
    }

    public record RuntimeRunEventView(
            long seq, String eventType, String payloadJson, Instant createdAt) {
    }

    public record RuntimeRunEventSlice(
            List<RuntimeRunEventView> items, boolean hasMore, long nextAfterSeq) {
        public RuntimeRunEventSlice {
            items = List.copyOf(items);
        }
    }

    public record RuntimeCatalogGroupView(
            String code, String name, String description, long memberCount) {
    }

    public record RuntimeCatalogMemberView(
            String memberType,
            long memberId,
            String memberCode,
            String name,
            String description,
            String iconUrl,
            String visibility,
            long versionId,
            String version,
            String defaultModelCode,
            List<String> models) {
        public RuntimeCatalogMemberView {
            models = List.copyOf(models);
        }
    }

    public record RuntimeCatalogModelView(
            String modelCode,
            String displayName,
            String capability,
            BigDecimal unitCost,
            List<String> memberCodes) {
        public RuntimeCatalogModelView {
            memberCodes = List.copyOf(memberCodes);
        }
    }

    public record RuntimeImpactReference(
            String resourceType, long resourceId, String code, String name, Long versionId, String detail) {
    }

    public record RuntimeImpactView(
            String targetType,
            String targetCode,
            List<RuntimeImpactReference> references,
            long total,
            boolean retired,
            Instant retiredAt) {
        public RuntimeImpactView {
            references = List.copyOf(references);
        }
    }

    public record RuntimeRetireView(
            String targetType,
            String targetCode,
            boolean retired,
            Instant retiredAt,
            List<RuntimeImpactReference> references,
            long affectedCount) {
        public RuntimeRetireView {
            references = List.copyOf(references);
        }
    }
}
