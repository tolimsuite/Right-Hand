package cn.tolim.righthand.application.core.compose.service;

import cn.tolim.righthand.application.core.compose.dto.VoicePreviewRequest;
import cn.tolim.righthand.application.core.compose.dto.VoicePreviewResult;

public interface VoicePreviewService {

    VoicePreviewResult preview(VoicePreviewRequest request);
}
