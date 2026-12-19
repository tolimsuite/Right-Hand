package cn.tolim.righthand.application.core.media.reconciliation;

import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;

public record AuthoritativeProviderTaskQuery(
        Outcome outcome, ProviderTaskResult taskResult, String adapterCode, String errorCode) {
    public enum Outcome {
        EVIDENCE,
        UNKNOWN,
        UNSUPPORTED
    }

    public static AuthoritativeProviderTaskQuery evidence(String adapterCode, ProviderTaskResult result) {
        return new AuthoritativeProviderTaskQuery(Outcome.EVIDENCE, result, adapterCode, null);
    }

    public static AuthoritativeProviderTaskQuery unknown(String adapterCode, String errorCode) {
        return new AuthoritativeProviderTaskQuery(Outcome.UNKNOWN, null, adapterCode, errorCode);
    }

    public static AuthoritativeProviderTaskQuery unsupported(String adapterCode, String errorCode) {
        return new AuthoritativeProviderTaskQuery(Outcome.UNSUPPORTED, null, adapterCode, errorCode);
    }
}
