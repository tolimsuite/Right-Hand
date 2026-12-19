package cn.tolim.righthand.application.core.compute;

public final class ComputeResourcesUnavailableException extends RuntimeException {
    public static final String CODE = "COMPUTE_RESOURCE_MAINTENANCE";

    public ComputeResourcesUnavailableException() {
        super("构建资源维护中，请稍后重试");
    }
}
