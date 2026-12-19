package cn.tolim.righthand.application.core.relay;

import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import java.util.List;
import java.util.Objects;

final class OfficialRelayDirectory {
    record Entry(String upstream, String owner, String modelCode, String kind, boolean showWithoutRecord) {}

    static final List<Entry> OWN = List.of(
            own("auto-hd", "visual-right-hand-official-auto-hd"),
            own("MiniMax-H3", "visual-right-hand-official-minimax-h3"),
            new Entry("MiniMax-H3-Max", OfficialRelayService.CODE, "minimax-h3-max-official", "OWN", false));

    private OfficialRelayDirectory() {}

    private static Entry own(String upstream, String code) {
        return new Entry(upstream, OfficialRelayService.CODE, code, "OWN", true);
    }

    static Entry resolve(RightHandAiModel model, RightHandAiProvider owner) {
        if (model == null
                || owner == null
                || !"0".equals(owner.getDelFlag())
                || !"0".equals(model.getDelFlag())
                || !Objects.equals(model.getProviderId(), owner.getId())) return null;
        String code = model.getModelCode();
        if (OfficialRelayService.CODE.equals(owner.getProviderCode())) {
            return OWN.stream()
                    .filter(row ->
                            row.modelCode().equals(code) && row.upstream().equals(model.getRealModelCode()))
                    .findFirst()
                    .orElse(null);
        }
        return "OFFICIAL".equals(owner.getProviderCategory()) ? resolveOfficial(model, owner.getProviderCode()) : null;
    }

    static Entry resolveOfficial(RightHandAiModel model, String ownerCode) {
        String code = model.getModelCode();
        if (code == null || code.isBlank() || !code.equals(model.getRealModelCode()) || reserved(code)) return null;
        return new Entry(code, ownerCode, code, "OFFICIAL", false);
    }

    static boolean reserved(String code) {
        return OWN.stream().anyMatch(row -> row.upstream().equals(code));
    }
}
