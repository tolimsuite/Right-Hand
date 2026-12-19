package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.annotation.Excel;
import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@TableName(value = "right_hand_ai_voice_library")
public class RightHandAiVoiceLibrary extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "所属服务商ID")
    private Long providerId;

    @Excel(name = "所属AI模型ID")
    private Long modelId;

    @Excel(name = "音色编码")
    private String voiceCode;

    @Excel(name = "展示名称")
    private String voiceName;

    @Excel(name = "头像图URL")
    private String avatarUrl;

    @Excel(name = "试听音频URL")
    private String sampleUrl;

    @Excel(name = "试听文案")
    private String sampleText;

    @Excel(name = "语言区域码")
    private String language;

    @Excel(name = "性别")
    private String gender;

    @Excel(name = "年龄段")
    private String ageRange;

    @Excel(name = "角色类型标签")
    private String characterTypes;

    @Excel(name = "使用场景标签")
    private String voiceStyles;

    @Excel(name = "音调风格标签")
    private String toneTags;

    @Excel(name = "情感标签")
    private String emotionTags;

    @Excel(name = "是否支持情感")
    private Boolean supportsEmotion;

    @Excel(name = "是否支持语速")
    private Boolean supportsSpeed;

    @Excel(name = "是否支持音调")
    private Boolean supportsPitch;

    @Excel(name = "默认语速")
    private BigDecimal defaultSpeed;

    @Excel(name = "默认音调")
    private BigDecimal defaultPitch;

    @Excel(name = "采样率")
    private Integer sampleRate;

    @Excel(name = "音频格式")
    private String audioFormat;

    @Excel(name = "下架时间", dateFormat = "yyyy-MM-dd HH:mm:ss")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date offlineTime;

    @Excel(name = "排序")
    private Integer sortOrder;

    @Excel(name = "状态")
    private String status;

    private String delFlag;
}
