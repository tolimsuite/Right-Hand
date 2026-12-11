package cn.tolim.righthand.communal.web;

public record ClientInfo(String userAgent, String ipAddress, String source) {

    public static ClientInfo of(String userAgent, String ipAddress, String source) {
        return new ClientInfo(userAgent, ipAddress, source);
    }
}
