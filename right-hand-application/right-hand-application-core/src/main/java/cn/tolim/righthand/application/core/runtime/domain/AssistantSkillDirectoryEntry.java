package cn.tolim.righthand.application.core.runtime.domain;

import lombok.Data;

@Data
public class AssistantSkillDirectoryEntry {
    private String code;
    private String name;
    private String description;
    private String iconUrl;
    private String versionId;
    private String packageDigest;
    private String ownerType;
    private String visibility;
    private String outputKind;
}
