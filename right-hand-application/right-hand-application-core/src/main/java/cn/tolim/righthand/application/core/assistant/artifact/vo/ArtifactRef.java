package cn.tolim.righthand.application.core.assistant.artifact.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ArtifactRef {
    private Long artifactId;
    private String logicalArtifactId;
    private Long revision;
    private String ref;
    private String contentHash;
    private String status;
}
