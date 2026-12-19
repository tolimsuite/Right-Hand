package cn.tolim.righthand.application.core.media.provider;

public class ProviderSubmissionOutcomeUnknownException extends RuntimeException {
    public ProviderSubmissionOutcomeUnknownException() {
        this(null);
    }

    public ProviderSubmissionOutcomeUnknownException(String diagnostic) {
        super(ProviderErrorSanitizer.safeMessage(diagnostic, "上游提交状态待核") + "；结果待核实，请勿重复提交");
    }
}
