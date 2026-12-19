package cn.tolim.righthand.application.core.compose.dto.timeline;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import lombok.Data;

@Data
@JsonInclude(JsonInclude.Include.ALWAYS)
public class TimelineVoiceItem {

    private Long audioRecordId;

    private String url;

    private Double durationSeconds;

    private Integer volume;

    private Boolean muted;

    private String ttsText;

    private Long voiceLibraryId;

    private Long voiceModelId;

    private String timbreCode;

    private String voiceName;

    private String emotion;

    private BigDecimal speed;

    private BigDecimal pitch;
}
