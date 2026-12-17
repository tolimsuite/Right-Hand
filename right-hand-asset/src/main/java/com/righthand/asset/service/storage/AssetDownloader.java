package com.righthand.asset.service.storage;

public interface AssetDownloader {
    DownloadedContent download(String url);
}
