package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.annotation.Excel;
import cn.tolim.righthand.communal.core.domain.BaseEntity;
import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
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
@TableName(value = "right_hand_gen_record")
public class RightHandGenRecord extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "用户ID")
    private Long userId;

    @Excel(name = "项目ID")
    private Long projectId;

    @Excel(name = "剧集ID(电影为0)")
    private Long episodeId;

    @Excel(name = "分镜脚本主表ID")
    private Long storyboardId;

    @Excel(name = "类型: image单图, grid九宫格, i2v图生视频, multi多参视频, edge首尾视频")
    private String genType;

    @Excel(name = "生成的URL")
    @MediaUrl
    private String fileUrl;

    @Excel(name = "大模型异步任务ID")
    private String taskId;

    @Excel(name = "生成状态", readConverterExp = "0=处理中,1=成功,2=失败")
    private Integer status;

    private String genParams;

    @TableField(value = "biz_seq")
    private Long bizSeq;

    @Excel(name = "关联的right_hand_ai_model")
    private Long modelId;

    @Excel(name = "最终生成提示词")
    private String promptText;

    @Excel(name = "用户自己输入的补充文本")
    private String userInputText;

    @Excel(name = "图生视频依赖的底图")
    private Long baseImageId;

    @Excel(name = "首尾帧视频依赖的首图")
    private Long firstImageId;

    @Excel(name = "首尾帧视频依赖的尾图")
    private Long lastImageId;

    @Excel(name = "视频时长")
    private Long videoDuration;

    @Excel(name = "音效描述")
    private String soundDesc;

    @Excel(name = "本次生成消耗的积分")
    private BigDecimal costCredits;

    @Excel(name = "是否被选为最终分镜(0否 1是)")
    private Integer isSelected;

    private String delFlag;
}
