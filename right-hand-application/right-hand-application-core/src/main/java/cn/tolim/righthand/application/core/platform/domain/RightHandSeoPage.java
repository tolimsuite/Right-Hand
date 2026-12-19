package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.util.Date;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@TableName("right_hand_seo_page")
public class RightHandSeoPage extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String sourceType;
    private String sourceId;
    private String pagePath;
    private String canonicalUrl;
    private String pageTitle;
    private String metaDescription;
    private String metaKeywords;

    @MediaUrl
    private String ogImageUrl;

    private Integer indexable;
    private Integer sitemapEnabled;
    private String contentHash;
    private Date sourceUpdateTime;
    private Date lastSeenTime;
    private String status;
    private String delFlag;
}
