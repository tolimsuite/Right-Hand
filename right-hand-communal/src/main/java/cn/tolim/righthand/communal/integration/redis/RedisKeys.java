package cn.tolim.righthand.communal.integration.redis;

public final class RedisKeys {
    private RedisKeys() {}

    public static String authLoginFail(String username) {
        return "right-hand:auth:login:fail:" + username;
    }

    public static String authLoginLock(String username) {
        return "right-hand:auth:login:lock:" + username;
    }

    public static String authRealCooldown(Long userId) {
        return "right-hand:auth:real:cooldown:" + userId;
    }

    public static String payNotifyLock(String orderNo) {
        return "right-hand:pay:notify:" + orderNo;
    }

    public static String extractLock(Long projectId, Long episodeId) {
        return "right-hand:extract:lock:" + projectId + ":" + (episodeId == null ? "0" : episodeId);
    }

    public static String extractCancelFlag(Long taskId) {
        return "right-hand:extract:cancel:" + taskId;
    }

    public static String extractBillingLock(Long taskId) {
        return "right-hand:extract:billing:lock:" + taskId;
    }

    public static String mediaBillingLock(Long taskId) {
        return "right-hand:media:billing:lock:" + taskId;
    }

    public static String mediaConcurrentGlobal() {
        return "right-hand:media:concurrent:global";
    }

    public static String mediaConcurrentUser(Long userId) {
        return "right-hand:media:concurrent:user:" + (userId == null ? "anonymous" : userId);
    }

    public static String formGenerateLock(Long assetId) {
        return "right-hand:form:generate:lock:" + assetId;
    }

    public static String formImageLock(Long formId) {
        return "right-hand:form:image:lock:" + formId;
    }

    public static String formCardLock(Long imageId) {
        return "right-hand:form:card:lock:" + imageId;
    }

    public static String formUpscaleLock(Long imageId) {
        return "right-hand:form:upscale:lock:" + imageId;
    }

    public static String formMultiViewLock(Long formId) {
        return "right-hand:form:multi-view:lock:" + formId;
    }

    public static String formEditChatLock(Long formId) {
        return "right-hand:form:edit-chat:lock:" + formId;
    }
}
