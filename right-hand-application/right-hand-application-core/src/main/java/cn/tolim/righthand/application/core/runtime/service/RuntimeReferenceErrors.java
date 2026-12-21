package cn.tolim.righthand.application.core.runtime.service;

import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.ApiErrorDetails;
import cn.tolim.righthand.support.result.ApiErrorDetails.DependencyReference;
import java.util.List;

public final class RuntimeReferenceErrors {
    private RuntimeReferenceErrors() {}

    public static DependencyReference reference(
            String type, Long id, String code, String name, String version, String purpose, String path) {
        DependencyReference ref = new DependencyReference();
        ref.setType(type);
        ref.setId(id == null ? null : String.valueOf(id));
        ref.setCode(code);
        ref.setName(name);
        ref.setVersion(version);
        ref.setPurpose(purpose);
        ref.setReason(Messages.get("error.application_core.runtime.service.runtime_reference_errors.2"));
        ref.setManagementPath(path);
        return ref;
    }

    public static void reject(List<DependencyReference> references, long total) {
        if (total <= 0) return;
        ApiErrorDetails details = new ApiErrorDetails();
        details.setErrorCode("RUNTIME_MEMBER_IN_USE");
        details.setTotalReferences(total);
        details.setReferences(references);
        details.setReason(Messages.get("error.application_core.runtime.service.runtime_reference_errors.3"));
        throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.runtime_reference_errors.1"), 409)
                .setClientErrorData(details);
    }
}
