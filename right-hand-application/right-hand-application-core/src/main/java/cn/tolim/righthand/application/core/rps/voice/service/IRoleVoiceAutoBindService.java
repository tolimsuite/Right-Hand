package cn.tolim.righthand.application.core.rps.voice.service;

public interface IRoleVoiceAutoBindService {
    void autoBindForEpisode(Long projectId, Long episodeId, Long userId);

    boolean rematchForCharacter(Long assetId, Long userId);
}
