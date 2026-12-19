package cn.tolim.righthand.application.core.media.cleanup;

import java.util.Collection;
import java.util.Map;

public interface IMediaOssCleanupService {
    void cleanupFiles(Collection<String> fileUrls);

    boolean cleanupFilesNow(Collection<String> fileUrls);

    Map<String, Boolean> cleanupFilesNowByFile(Collection<String> fileUrls);
}
