package cn.tolim.righthand.communal.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "right-hand")
public class RightHandAppConfig {
    private String name;

    private String version;

    private String copyrightYear;

    private static String profile;

    private static boolean addressEnabled;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }

    public String getCopyrightYear() {
        return copyrightYear;
    }

    public void setCopyrightYear(String copyrightYear) {
        this.copyrightYear = copyrightYear;
    }

    private static String privateProfile;

    public static void setPrivateProfile(String value) {
        privateProfile = value;
    }

    public static String getPrivateProfile() {
        if (privateProfile != null) return privateProfile;
        java.nio.file.Path path =
                java.nio.file.Path.of(getProfile()).toAbsolutePath().normalize();
        return path.resolveSibling(path.getFileName() + "-private").toString();
    }

    public static java.nio.file.Path getTemporaryDirectory() throws java.io.IOException {
        java.nio.file.Path path = java.nio.file.Path.of(getPrivateProfile(), "tmp");
        cn.tolim.righthand.communal.storage.LocalStorageMigration.validateRoot(
                path.toAbsolutePath().normalize().toString());
        return java.nio.file.Files.createDirectories(path);
    }

    public static String getProfile() {
        return profile;
    }

    public void setProfile(String profile) {
        RightHandAppConfig.profile = profile;
    }

    public static boolean isAddressEnabled() {
        return addressEnabled;
    }

    public void setAddressEnabled(boolean addressEnabled) {
        RightHandAppConfig.addressEnabled = addressEnabled;
    }

    public static String getImportPath() {
        return getProfile() + "/import";
    }

    public static String getAvatarPath() {
        return getProfile() + "/avatar";
    }

    public static String getDownloadPath() {
        return getProfile() + "/download/";
    }

    public static String getUploadPath() {
        return getProfile() + "/upload";
    }
}
