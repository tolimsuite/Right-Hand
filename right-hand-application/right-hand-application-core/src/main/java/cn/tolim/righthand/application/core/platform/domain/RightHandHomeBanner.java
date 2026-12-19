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
@TableName(value = "right_hand_home_banner")
public class RightHandHomeBanner extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "标题")
    private String title;

    @Excel(name = "简述")
    private String summary;

    @Excel(name = "资源类型", readConverterExp = "image=图片,video=视频,gif=动图")
    private String bannerType;

    @Excel(name = "资源地址")
    @MediaUrl
    private String resourceUrl;

    @Excel(name = "封面地址")
    @MediaUrl
    private String coverUrl;

    @Excel(name = "外链地址")
    private String linkUrl;

    @Excel(name = "跳转类型", readConverterExp = "none=无跳转,external=外部链接,internal=内部页面")
    private String linkType;

    @Excel(name = "排序")
    private Integer sortOrder;

    @Excel(name = "状态", readConverterExp = "0=显示,1=隐藏")
    private String status;

    @Excel(name = "生效开始时间", width = 30, dateFormat = "yyyy-MM-dd HH:mm:ss")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date startTime;

    @Excel(name = "生效结束时间", width = 30, dateFormat = "yyyy-MM-dd HH:mm:ss")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date endTime;

    private String delFlag;
}
