package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.web.ApiPaths;

public final class ApiRoutes {

    public static final String V1 = ApiPaths.PREFIX;
    public static final String TASKS = V1 + "/tasks";
    public static final String TASKS_BATCH = TASKS + "/batch";
    public static final String MEDIA_TASKS = V1 + "/media/tasks";
    public static final String USAGE = V1 + "/usage";
    public static final String BILLING = V1 + "/billing";
    public static final String CANVASES = V1 + "/canvases";
    public static final String CANVAS_LEASES = CANVASES + "/{canvasId}/leases";
    public static final String CANVAS_IMPORT = CANVASES + "/import";
    public static final String CANVAS_NODE_TYPES = V1 + "/canvas-node-types";
    public static final String CANVAS_TEMPLATES = V1 + "/canvas-templates";
    public static final String CANVAS_STORYBOARDS = CANVASES + "/{canvasId}/storyboards";
    public static final String CANVAS_TIMELINE = CANVASES + "/{canvasId}/timeline";
    public static final String CANVAS_WORLD_SCENES = CANVASES + "/{canvasId}/world-scenes";
    public static final String SHARES = V1 + "/shares";
    public static final String UPLOADS = V1 + "/uploads";
    public static final String ASSETS = V1 + "/assets";
    public static final String ASSET_VIDEO_COMPOSITIONS = ASSETS + "/video-compositions";
    public static final String CHANNELS = V1 + "/channels";
    public static final String CHANNELS_HEALTH = CHANNELS + "/health";
    public static final String CHANNELS_USAGE = CHANNELS + "/usage";
    public static final String PROTOCOLS = V1 + "/protocols";
    public static final String PLUGINS = V1 + "/plugins";
    public static final String VOICE_PROFILES = V1 + "/voice-profiles";
    public static final String SUBJECTS = V1 + "/subjects";
    public static final String USERS = V1 + "/users";
    public static final String ROLES = V1 + "/roles";
    public static final String PERMISSIONS = V1 + "/permissions";
    public static final String NOTIFICATIONS = V1 + "/notifications";
    public static final String ADMIN_NOTIFICATIONS = V1 + "/admin/notifications";
    public static final String NOTIFICATIONS_BROADCAST = ADMIN_NOTIFICATIONS + "/broadcast";
    public static final String NOTIFICATIONS_UNREAD_COUNT = NOTIFICATIONS + "/unread-count";
    public static final String ME = V1 + "/me";
    public static final String SESSION = V1 + "/session";
    public static final String SESSION_LOGOUT = SESSION + "/logout";

    private ApiRoutes() {
    }
}
