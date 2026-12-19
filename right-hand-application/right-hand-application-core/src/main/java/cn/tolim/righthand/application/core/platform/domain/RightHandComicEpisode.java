package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.annotation.Excel;
import cn.tolim.righthand.communal.core.domain.BaseEntity;
import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@TableName(value = "right_hand_comic_episode")
public class RightHandComicEpisode extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "所属项目ID")
    private Long projectId;

    @Excel(name = "第几集")
    private Long episodeNo;

    @Excel(name = "单集标题")
    private String comicTitle;

    private String pendingComicTitle;

    @Excel(name = "单集描述")
    private String comicDesc;

    private String pendingComicDesc;

    @Excel(name = "单集封面图")
    @MediaUrl
    private String comicCoverUrl;

    @MediaUrl
    private String pendingComicCoverUrl;

    @Excel(name = "所属用户ID")
    private Long userId;

    @Excel(name = "生成模式(economy, performance)")
    private String genMode;

    @Excel(name = "创作模式(i2v, multi)")
    private String creationMode;

    @Excel(name = "当前步骤")
    private Integer currentStep;

    @Excel(name = "状态(0草稿 1制作中 2完成未审核 3审核中 4审核通过 5审核失败)")
    private Integer status;

    @Excel(name = "状态原因")
    private String statusReason;

    private String delFlag;
}
