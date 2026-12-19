package cn.tolim.righthand.application.core.platform.service.support;

import cn.tolim.righthand.support.result.ApiErrorDetails.DependencyReference;
import java.util.List;
import java.util.Set;

public interface ModelReferenceContributor {
    List<DependencyReference> references(Set<Long> modelIds, Set<String> capabilityCodes);

    record ReferencePage(long total, List<DependencyReference> items) {}

    default ReferencePage page(Set<Long> modelIds, Set<String> capabilityCodes, long offset, int limit) {
        List<DependencyReference> refs = references(modelIds, capabilityCodes);
        return new ReferencePage(
                refs.size(), refs.stream().skip(offset).limit(limit).toList());
    }
}
