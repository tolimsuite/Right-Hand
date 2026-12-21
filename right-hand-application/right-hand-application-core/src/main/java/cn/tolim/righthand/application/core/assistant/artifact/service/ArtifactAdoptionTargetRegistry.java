package cn.tolim.righthand.application.core.assistant.artifact.service;

import cn.tolim.righthand.application.core.assistant.error.AssistantServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class ArtifactAdoptionTargetRegistry {
    private final Map<String, ArtifactAdoptionTarget> targets;

    public ArtifactAdoptionTargetRegistry(List<ArtifactAdoptionTarget> targets) {
        this.targets = targets.stream()
                .collect(Collectors.toUnmodifiableMap(
                        target -> target.targetKind().toUpperCase(Locale.ROOT), Function.identity()));
    }

    public ArtifactAdoptionTarget require(String targetKind) {
        ArtifactAdoptionTarget target = targetKind == null ? null : targets.get(targetKind.toUpperCase(Locale.ROOT));
        if (target == null) {
            throw new AssistantServiceException(
                    HttpStatus.UNPROCESSABLE_ENTITY.value(),
                    "ARTIFACT_ADOPTION_UNAVAILABLE",
                    Messages.get(
                            "error.application_core.assistant.artifact.service.artifact_adoption_target_registry.1"),
                    targetKind);
        }
        return target;
    }

    public List<ArtifactAdoptionTarget.Capability> inspect(ArtifactAdoptionTarget.CapabilityContext context) {
        return targets.values().stream()
                .map(target -> target.inspect(context))
                .filter(java.util.Objects::nonNull)
                .toList();
    }
}
