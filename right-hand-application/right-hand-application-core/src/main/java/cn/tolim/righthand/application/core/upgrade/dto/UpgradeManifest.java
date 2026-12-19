package cn.tolim.righthand.application.core.upgrade.dto;

import java.util.List;
import java.util.Map;
import lombok.Data;

@Data
public class UpgradeManifest {

    private Integer schemaVersion;

    private String product;

    private String productVersion;

    private String channel;

    private String publishedAt;

    private String minimumVersion;

    private String releaseNotes;

    private String packageUrl;

    private List<String> packageMirrors;

    private String packageSha256;

    private Boolean sourceBuild;

    private ComponentRelease componentRelease;

    @Data
    public static class ComponentRelease {
        private String baselineProductVersion;
        private Map<String, String> revisions;
    }

    private ReleasePages releasePages;

    private String docsUrl;

    private String promptDocsUrl;

    private OfficialApi officialApi;

    private Updater updater;

    private List<RollbackRelease> rollbackReleases;

    private UpgradeManifest beta;

    @Data
    public static class ReleasePages {

        private String gitee;

        private String github;
    }

    @Data
    public static class OfficialApi {

        private String baseUrl;

        private String websiteUrl;
    }

    @Data
    public static class Updater {

        private String version;

        private String downloadUrl;

        private Map<String, UpdaterPackage> packages;
    }

    @Data
    public static class UpdaterPackage {

        private String url;

        private List<String> mirrors;

        private String sha256;
    }

    @Data
    public static class RollbackRelease {

        private String version;

        private String publishedAt;

        private String packageUrl;

        private List<String> mirrors;

        private String sha256;

        private String databaseRollback;

        private Boolean databaseCompatible;

        private String notes;
    }
}
