package cn.tolim.righthand.application.core.common.error;

public final class RefundStatusMapper {

    public static final String NOT_REQUIRED = "NOT_REQUIRED";
    public static final String PENDING = "PENDING";
    public static final String DONE = "DONE";
    public static final String PARTIAL = "PARTIAL";
    public static final String NONE = "NONE";

    private RefundStatusMapper() {}

    public static String resolve(String taskStatus, String billingStatus) {
        if (billingStatus == null) {
            return NONE;
        }
        if ("SUCCEEDED".equals(taskStatus)) {
            return NOT_REQUIRED;
        }
        switch (billingStatus) {
            case "INIT":
                return NOT_REQUIRED;
            case "FROZEN":
            case "REFUNDING":
                return PENDING;
            case "FAILED":
                return NOT_REQUIRED;
            case "SUCCESS":
            case "SETTLING":
                return NONE;
            case "PARTIAL_SUCCESS":
                return PARTIAL;
            default:
                return NONE;
        }
    }

    public static String resolveWithFrozen(String taskStatus, String billingStatus, boolean hasFrozen) {
        if (billingStatus == null) {
            return NONE;
        }
        if ("SUCCEEDED".equals(taskStatus)) {
            return NOT_REQUIRED;
        }
        switch (billingStatus) {
            case "INIT":
                return NOT_REQUIRED;
            case "FROZEN":
            case "REFUNDING":
                return PENDING;
            case "FAILED":
                return hasFrozen ? DONE : NOT_REQUIRED;
            case "SUCCESS":
            case "SETTLING":
                return NONE;
            case "PARTIAL_SUCCESS":
                return PARTIAL;
            default:
                return NONE;
        }
    }
}
