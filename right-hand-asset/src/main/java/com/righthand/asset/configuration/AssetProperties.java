package com.righthand.asset.configuration;

import com.righthand.asset.service.storage.AssetStorageProvider;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "right-hand.asset")
public class AssetProperties {
    private boolean downloadEnabled = true;
    private String storageRoot = "./data/assets";
    private long maxDownloadBytes = 50L * 1024 * 1024;
    private long maxUploadBytes = 25L * 1024 * 1024;
    private List<String> allowedHosts = new ArrayList<>();
    private AssetStorageProvider storageProvider = AssetStorageProvider.LOCAL;
    private Remote remote = new Remote();

    public boolean isDownloadEnabled() {
        return downloadEnabled;
    }

    public void setDownloadEnabled(boolean downloadEnabled) {
        this.downloadEnabled = downloadEnabled;
    }

    public String getStorageRoot() {
        return storageRoot;
    }

    public void setStorageRoot(String storageRoot) {
        this.storageRoot = storageRoot;
    }

    public long getMaxDownloadBytes() {
        return maxDownloadBytes;
    }

    public void setMaxDownloadBytes(long maxDownloadBytes) {
        this.maxDownloadBytes = maxDownloadBytes;
    }

    public long getMaxUploadBytes() {
        return maxUploadBytes;
    }

    public void setMaxUploadBytes(long maxUploadBytes) {
        this.maxUploadBytes = maxUploadBytes;
    }

    public List<String> getAllowedHosts() {
        return allowedHosts;
    }

    public void setAllowedHosts(List<String> allowedHosts) {
        this.allowedHosts = new ArrayList<>(allowedHosts);
    }

    public AssetStorageProvider getStorageProvider() {
        return storageProvider;
    }

    public void setStorageProvider(AssetStorageProvider storageProvider) {
        this.storageProvider = storageProvider;
    }

    public Remote getRemote() {
        return remote;
    }

    public void setRemote(Remote remote) {
        this.remote = remote;
    }

    public static class Remote {
        private String baseUrl;
        private String token;
        private List<String> allowedHosts = new ArrayList<>();

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getToken() {
            return token;
        }

        public void setToken(String token) {
            this.token = token;
        }

        public List<String> getAllowedHosts() {
            return allowedHosts;
        }

        public void setAllowedHosts(List<String> allowedHosts) {
            this.allowedHosts = new ArrayList<>(allowedHosts);
        }
    }
}
