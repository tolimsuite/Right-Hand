package cn.tolim.righthand.application.core.assistant.effect;

public interface AssistantArtifactAdoptionEffectProjector {
    String targetKind();

    AssistantTargetEffectProjection project(VerifiedArtifactAdoptionEffect effect);
}
