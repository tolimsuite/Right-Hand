package cn.tolim.righthand.application.core.upgrade.dto;

import java.util.List;
import lombok.Data;

@Data
public class UpgradeStatusVo {

    private String currentVersion;

    private String latestVersion;

    private boolean hasUpdate;

    private String minimumVersion;

    private boolean belowMinimumVersion;

    private List<String> updateComponents;

    private String releaseNotes;

    private String giteeReleaseUrl;

    private String githubReleaseUrl;

    private String latestChannel;

    private String docsUrl;

    private String promptDocsUrl;

    private String publishedAt;

    private String checkedAt;

    private String checkError;

    private String manifestUrl;

    private String updaterDownloadUrl;

    private UpdaterStatusVo updater;

    private UpgradeHostResourceVo hostResources;

    private OfficialApiStatusVo officialApi;

    private List<UpgradeManifest.RollbackRelease> rollbackReleases;
}
