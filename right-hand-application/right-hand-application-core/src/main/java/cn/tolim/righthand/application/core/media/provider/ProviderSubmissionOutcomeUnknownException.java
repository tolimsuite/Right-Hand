package cn.tolim.righthand.application.core.media.provider;

import cn.tolim.righthand.support.i18n.Messages;

public class ProviderSubmissionOutcomeUnknownException extends RuntimeException {
    public ProviderSubmissionOutcomeUnknownException() {
        this(null);
    }

    public ProviderSubmissionOutcomeUnknownException(String diagnostic) {
        super(ProviderErrorSanitizer.safeMessage(
                        diagnostic,
                        Messages.get(
                                "error.application_core.media.provider.provider_submission_outcome_unknown_exception.1"))
                + "；结果待核实，请勿重复提交");
    }
}
