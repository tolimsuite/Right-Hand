package cn.tolim.righthand.application.core.businessscene;

import java.util.List;

public interface BusinessEntrypointProvider {
    record Reference(String kind, String code, String versionId) {}

    record Descriptor(
            Reference reference,
            String name,
            String packageDigest,
            String defaultModelCode,
            List<String> selectableModelCodes,
            List<Reference> dependencies) {}

    record Selection(Reference reference, boolean defaultEntry) {}

    String code();

    List<Descriptor> options(String sceneCode);

    Descriptor resolve(String sceneCode, Reference reference);

    default void activate(String sceneCode, List<Selection> selections, String actor) {}
}
