package cn.tolim.righthand.application.core.compose.service;

import cn.tolim.righthand.application.core.compose.dto.EpisodeFinalVideoDownloadRequest;
import jakarta.servlet.http.HttpServletResponse;

public interface EpisodeFinalVideoDownloadService {

    void streamFinalVideo(EpisodeFinalVideoDownloadRequest request, HttpServletResponse response);
}
