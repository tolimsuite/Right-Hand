package cn.tolim.righthand.application.core.compose.domain;

import lombok.Data;

@Data
public class ComposeStorageSnapshot {
    private String mode;
    private String bucket;
    private String region;
    private String endpoint;
    private String prefix;
    private String resourceAccessDomain;
}
