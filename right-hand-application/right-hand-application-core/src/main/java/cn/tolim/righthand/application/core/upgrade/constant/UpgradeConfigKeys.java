package cn.tolim.righthand.application.core.upgrade.constant;

public final class UpgradeConfigKeys {

    public static final String CATEGORY_SYSTEM_UPGRADE = "system_upgrade";

    public static final String KEY_MANIFEST_URL = "manifest_url";

    public static final String DEFAULT_MANIFEST_URL = "https://cdn.aidstudio.com.cn/aid/release/latest.json";

    public static final String DEFAULT_DOCS_URL = "https://gzxxaitdb.feishu.cn/docx/LZ5zdesEgo1z4Mxc7OWc7zTHnJc";

    public static final String DEFAULT_PROMPT_DOCS_URL =
            "https://gitee.com/gzxx-2025/aid-studio/blob/master/doc/%E6%8F%90%E7%A4%BA%E8%AF%8D%E5%BC%80%E5%8F%91%E6%8C%87%E5%8D%97.md";

    public static final String KEY_UPDATER_DOWNLOAD_URL = "updater_download_url";

    public static final String DEFAULT_UPDATER_DOWNLOAD_URL = "https://gitee.com/gzxx-2025/aid-studio/releases";

    public static final String KEY_UPDATER_HEALTH_FILE = "updater_health_file";

    public static final String DEFAULT_UPDATER_HEALTH_FILE = "/var/lib/right-hand-updater/health.json";

    public static final String KEY_UPDATER_TASK_FILE = "updater_task_file";

    public static final String DEFAULT_UPDATER_TASK_FILE = "/var/lib/right-hand-updater/inbox/task.json";

    public static final String KEY_RELEASE_CHANNEL = "release_channel";

    public static final String CHANNEL_STABLE = "stable";

    public static final String CHANNEL_ALL = "all";

    public static final String STABLE_MANIFEST_FILE = "latest.json";

    public static final String KEY_KEEP_BACKUPS = "keep_backups";

    public static final int DEFAULT_KEEP_BACKUPS = 1;

    public static final int MIN_KEEP_BACKUPS = 1;

    public static final int MAX_KEEP_BACKUPS = 50;

    public static final String CATEGORY_OFFICIAL_GATEWAY = "official_gateway";

    public static final String KEY_GATEWAY_ENABLED = "enabled";

    public static final String KEY_GATEWAY_BASE_URL = "base_url";

    public static final String DEFAULT_OFFICIAL_API_BASE_URL = "";

    public static final String KEY_GATEWAY_API_KEY = "api_key";

    public static final String KEY_GATEWAY_EXCLUDED_MODEL_IDS = "excluded_model_ids";

    public static final String KEY_GATEWAY_EXCLUDED_PROVIDER_IDS = "excluded_provider_ids";

    private UpgradeConfigKeys() {}
}
