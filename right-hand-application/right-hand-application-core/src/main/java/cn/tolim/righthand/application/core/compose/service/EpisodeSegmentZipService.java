package cn.tolim.righthand.application.core.compose.service;

import cn.tolim.righthand.application.core.compose.dto.EpisodeSegmentZipDownloadRequest;
import jakarta.servlet.http.HttpServletResponse;

public interface EpisodeSegmentZipService {

    void streamSegmentsZip(EpisodeSegmentZipDownloadRequest request, HttpServletResponse response);
}
