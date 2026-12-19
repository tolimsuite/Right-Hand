package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.annotation.Excel;
import cn.tolim.righthand.communal.core.domain.BaseEntity;
import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.baomidou.mybatisplus.annotation.IdType;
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
@TableName(value = "right_hand_notice")
public class RightHandNotice extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "公告标题")
    private String title;

    @Excel(name = "公告描述")
    private String description;

    @Excel(name = "图片地址")
    @MediaUrl
    private String imageUrl;

    @Excel(name = "是否视频", readConverterExp = "0=否,1=是")
    private String isVideo;

    @Excel(name = "视频地址")
    @MediaUrl
    private String videoUrl;

    @Excel(name = "公告内容")
    private String content;

    @Excel(name = "公告类型", readConverterExp = "system=系统公告,activity=活动公告,update=更新公告")
    private String noticeType;

    @Excel(name = "是否置顶", readConverterExp = "0=否,1=是")
    private String isTop;

    @Excel(name = "排序")
    private Integer sortOrder;

    @Excel(name = "浏览次数")
    private Long viewCount;

    @Excel(name = "状态", readConverterExp = "0=显示,1=隐藏")
    private String status;

    @Excel(name = "发布时间", width = 30, dateFormat = "yyyy-MM-dd HH:mm:ss")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date publishTime;

    @Excel(name = "生效开始时间", width = 30, dateFormat = "yyyy-MM-dd HH:mm:ss")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date startTime;

    @Excel(name = "生效结束时间", width = 30, dateFormat = "yyyy-MM-dd HH:mm:ss")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date endTime;

    private String delFlag;
}
