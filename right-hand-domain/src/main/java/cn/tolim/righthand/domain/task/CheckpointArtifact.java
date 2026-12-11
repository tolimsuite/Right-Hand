package cn.tolim.righthand.domain.task;

import cn.tolim.righthand.communal.validation.Validate;

import java.util.regex.Pattern;

public record CheckpointArtifact(String uri, String sha256, Long sizeBytes) {

    private static final Pattern SHA256 = Pattern.compile("^[a-f0-9]{64}$");

    public CheckpointArtifact {
        Validate.notBlank(uri, "uri");
        Validate.matches(sha256, "sha256", SHA256);
        if (sizeBytes != null) {
            Validate.range(sizeBytes, "sizeBytes", 0, Long.MAX_VALUE);
        }
    }
}
