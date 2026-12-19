package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.annotation.Excel;
import cn.tolim.righthand.communal.core.domain.BaseEntity;
import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.io.Serializable;
import java.util.Date;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@TableName(value = "right_hand_comic_project")
public class RightHandComicProject extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "所属用户ID")
    private Long userId;

    @Excel(name = "项目名称")
    private String projectName;

    @Excel(name = "项目描述")
    private String projectDesc;

    private String pendingProjectName;

    private String pendingProjectDesc;

    @Excel(name = "类型: series剧集, movie电影")
    private String projectType;

    @Excel(name = "封面图")
    @MediaUrl
    private String coverUrl;

    @MediaUrl
    private String pendingCoverUrl;

    @Excel(name = "画面比例(16:9, 9:16等)")
    private String aspectRatio;

    @Excel(name = "剧本类型(剧情演绎, 真人解说)")
    private String scriptType;

    @Excel(name = "视频风格名称")
    private String videoStyleType;

    @Excel(name = "视频风格值")
    private String videoStyleValue;

    private String styleSource;

    private Long styleAssetId;

    @ToString.Exclude
    private String hiddenStylePromptJson;

    @Excel(name = "默认生成模式(economy经济, performance性能)")
    private String defaultGenMode;

    @Excel(name = "默认创作模式(i2v图生视频, multi多参生视频)")
    private String defaultCreationMode;

    @Excel(name = "当前步骤")
    private Integer currentStep;

    @Excel(name = "状态(0草稿 1制作中  2完成未提交 3审核中 4审核通过 5审核失败)")
    private Integer status;

    @Excel(name = "状态原因")
    private String statusReason;

    @Excel(name = "项目是否公开")
    private String isPublic;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @TableField(value = "publish_time")
    private Date publishTime;

    private String allowPreview;

    private String allowCopy;

    private Long publishedSnapshotId;

    private Long sourceProjectId;

    private Long sourceSnapshotId;

    private String copyLabel;

    private Long copyCount;

    private String delFlag;
}
