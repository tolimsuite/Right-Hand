package cn.tolim.righthand.application.core.voice.vo;

import java.util.List;
import lombok.Data;

@Data
public class RemoteVoiceFetchResultVO {
    private List<RemoteVoiceVO> voices;

    private Integer remoteCount;

    private Integer localCount;
}
