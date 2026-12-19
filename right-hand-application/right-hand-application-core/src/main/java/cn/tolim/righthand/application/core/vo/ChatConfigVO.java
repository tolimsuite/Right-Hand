package cn.tolim.righthand.application.core.vo;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class ChatConfigVO extends BaseEntity {

    private Long id;

    private String category;

    private String configName;

    private String configValue;

    private String configDict;

    private String remark;

    private String updateIp;
}
