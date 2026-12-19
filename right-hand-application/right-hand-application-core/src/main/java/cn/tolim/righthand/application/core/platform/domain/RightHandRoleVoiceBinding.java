package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.annotation.Excel;
import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.math.BigDecimal;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@TableName(value = "right_hand_role_voice_binding")
public class RightHandRoleVoiceBinding extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "角色ID")
    private Long assetId;

    @Excel(name = "项目ID")
    private Long projectId;

    @Excel(name = "剧集ID")
    private Long episodeId;

    @Excel(name = "用户ID")
    private Long userId;

    @Excel(name = "音色ID")
    private Long voiceLibraryId;

    private Long personalAudioAssetId;

    @Excel(name = "音色编码")
    private String voiceCode;

    @Excel(name = "音色模型ID")
    private Long modelId;

    @Excel(name = "音色服务商ID")
    private Long providerId;

    @Excel(name = "音色名")
    private String voiceName;

    @Excel(name = "音色头像")
    private String avatarUrl;

    @Excel(name = "试听音频")
    private String sampleUrl;

    @Excel(name = "试听文案")
    private String sampleText;

    @Excel(name = "试听时长")
    private Integer sampleDurationMs;

    @Excel(name = "参考音频ID")
    private Long referenceAudioId;

    @Excel(name = "参考音频地址")
    private String referenceAudioUrl;

    @Excel(name = "参考音频时长")
    private Integer referenceAudioDurationMs;

    @Excel(name = "语言")
    private String language;

    @Excel(name = "性别")
    private String gender;

    @Excel(name = "年龄段")
    private String ageRange;

    @Excel(name = "覆盖语速")
    private BigDecimal overrideSpeed;

    @Excel(name = "覆盖音调")
    private BigDecimal overridePitch;

    @Excel(name = "覆盖情感")
    private String overrideEmotion;

    @Excel(name = "状态")
    private String status;

    private String delFlag;
}
