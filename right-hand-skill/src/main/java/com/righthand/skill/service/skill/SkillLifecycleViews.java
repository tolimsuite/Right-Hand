package com.righthand.skill.service.skill;

import com.righthand.skill.service.resource.SkillResourceView;
import com.righthand.skill.service.run.SkillRunView;
import com.righthand.skill.service.version.SkillDraftPayload;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class SkillLifecycleViews {
    private SkillLifecycleViews() {
    }

    public record SkillMgtView(
            long id,
            String code,
            String name,
            String description,
            String capabilityDescription,
            String iconUrl,
            String status,
            String visibility,
            String invocationScope,
            Long ownerUserId,
            Long currentVersionId,
            String coverUrl,
            String coverAltText,
            Integer coverWidth,
            Integer coverHeight,
            String moderationReason,
            Instant deletedAt,
            Instant createdAt,
            Instant updatedAt,
            List<SkillVersionDetailView> versions) {
        public SkillMgtView {
            versions = List.copyOf(versions);
        }
    }

    public record SkillVersionDetailView(
            long id,
            long skillId,
            String version,
            String manifestJson,
            String packageDigest,
            boolean trial,
            boolean current,
            Instant createdAt,
            List<SkillDependencyView> dependencies,
            List<SkillResourceView> resources) {
        public SkillVersionDetailView {
            dependencies = List.copyOf(dependencies);
            resources = List.copyOf(resources);
        }
    }

    public record SkillDependencyView(
            long id,
            long childSkillId,
            String childSkillCode,
            String childSkillName,
            long childVersionId,
            String childVersion,
            String relationKey,
            boolean required) {
    }

    public record SkillDraftView(
            Long draftId,
            long skillId,
            Long baseVersionId,
            boolean persisted,
            String digest,
            Instant createdAt,
            Instant updatedAt,
            SkillDraftPayload payload) {
    }

    public record SkillValidationIssue(String field, String message) {
    }

    public record SkillValidationView(boolean valid, List<SkillValidationIssue> issues) {
        public SkillValidationView {
            issues = List.copyOf(issues);
        }
    }

    public record SkillModelOption(
            String modelCode,
            String displayName,
            String capability,
            BigDecimal unitCost,
            String providerCode,
            String providerDisplayName,
            String protocol) {
    }

    public record SkillDependencyLabel(
            long versionId,
            long skillId,
            String skillCode,
            String skillName,
            String version,
            String packageDigest) {
    }

    public record SkillPublicationSettingsView(
            boolean allowUserPublicSkills, Instant updatedAt, Long updatedByUserId) {
    }

    public record SkillOptionView(
            long skillId,
            String code,
            String name,
            String description,
            String visibility,
            String status,
            Long currentVersionId,
            List<SkillOptionVersionView> versions) {
        public SkillOptionView {
            versions = List.copyOf(versions);
        }
    }

    public record SkillOptionVersionView(
            long versionId, String version, String packageDigest, boolean current) {
    }

    public record SkillCatalogEntryView(
            long skillId,
            String skillCode,
            String name,
            String description,
            String iconUrl,
            long versionId,
            String version,
            String defaultModelCode,
            List<String> selectableModelCodes) {
        public SkillCatalogEntryView {
            selectableModelCodes = List.copyOf(selectableModelCodes);
        }
    }

    public record SkillInputQuestion(String name, boolean required) {
    }

    public record SkillInputRequestView(
            long id,
            long runId,
            String contextVersion,
            String schemaDigest,
            List<SkillInputQuestion> questions,
            String status,
            Instant createdAt,
            Instant respondedAt) {
        public SkillInputRequestView {
            questions = List.copyOf(questions);
        }
    }

    public record SkillRuntimeRunView(SkillRunView run, SkillInputRequestView pendingInput) {
    }

    public record SkillRunEventView(
            long seq, String eventType, String payloadJson, Instant createdAt) {
    }

    public record SkillRunEventSlice(
            List<SkillRunEventView> items, boolean hasMore, long nextAfterSeq) {
        public SkillRunEventSlice {
            items = List.copyOf(items);
        }
    }

    public record StyleAnalysisView(
            long id,
            long ownerUserId,
            String imageUrl,
            String requestId,
            String status,
            String resultJson,
            String errorMessage,
            Instant createdAt,
            Instant updatedAt) {
    }
}
