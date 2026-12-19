package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.annotation.Excel;
import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@TableName(value = "right_hand_comic_script")
public class RightHandComicScript extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "项目ID")
    private Long projectId;

    @Excel(name = "集数ID(电影为0)")
    private Long episodeId;

    @Excel(name = "所属用户ID")
    private Long userId;

    @Excel(name = "用户上传的原版剧本")
    private String originalText;

    @JsonIgnore
    @TableField(
            value = "simplified_text",
            select = false,
            insertStrategy = FieldStrategy.NEVER,
            updateStrategy = FieldStrategy.NEVER)
    private String simplifiedText;

    @Excel(name = "是否已执行资产提取(0否 1是)")
    private Integer isExtracted;

    @Excel(name = "剧集版本")
    private Integer comicVersion;

    @Excel(name = "状态(0草稿 1使用 2历史版本)")
    private Integer status;

    private String delFlag;
}
