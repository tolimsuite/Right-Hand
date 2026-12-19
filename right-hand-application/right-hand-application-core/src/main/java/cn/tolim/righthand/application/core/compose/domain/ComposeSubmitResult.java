package cn.tolim.righthand.application.core.compose.domain;

import lombok.Data;

@Data
public class ComposeSubmitResult {

    private Long mediaTaskId;

    private String providerTaskId;

    private long estimatedSeconds;
}
