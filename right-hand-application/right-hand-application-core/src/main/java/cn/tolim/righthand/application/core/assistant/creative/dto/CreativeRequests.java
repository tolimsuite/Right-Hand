package cn.tolim.righthand.application.core.assistant.creative.dto;

import cn.tolim.righthand.application.core.assistant.dto.AssistantRequests;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;

public final class CreativeRequests {
    private CreativeRequests() {}

    @Data
    public static class SourceIngest {
        private String sourceKind;
        private String sourceObjectId;
        private String sourceRevision;
        private String contentHash;
        private Integer maxChunkChars;
    }

    @Data
    public static class SourceChunkRead {
        private Long sourceRevisionId;
        private Integer afterChunkIndex = -1;
        private Integer limit = 20;
    }

    @Data
    public static class Strategy {
        private String mode;
        private String targetFormat;
        private Integer targetWordCount;
        private Integer episodeCount;
        private Integer sourceCharCount;
        private List<String> constraints = new ArrayList<>();
    }

    @Data
    public static class TextSubmit {
        private String modelCode;
        private String resolvedCapabilityCode;
        private String prompt;
        private String logicalArtifactId;
        private String artifactType;
        private Long targetArtifactId;
        private List<CreativeMaterializationRequests.SourceUse> sources = new ArrayList<>();
        private Integer maxOutputTokens;
        private Double temperature;
    }

    @Data
    public static class PreparedTextSubmit {
        private TextSubmit creativeRequest;
        private MediaTextGenerateRequest mediaRequest;
        private List<AssistantRequests.ContextRef> targetRefs = new ArrayList<>();
        private String subjectArtifactRef;
        private String subjectContentHash;
        private String submissionPromptDigest;
        private String modelInvocationIdentity;
        private String normalizedRequestDigest;
        private String serverIdentityDigest;
    }
}
