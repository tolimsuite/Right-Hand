package cn.tolim.righthand.application.core.businessscene.domain;

import com.baomidou.mybatisplus.annotation.*;
import java.util.Date;
import lombok.Data;

@Data
@TableName("right_hand_business_entrypoint")
public class RightHandBusinessEntrypoint {
    @TableId(type = IdType.AUTO)
    private Long id;

    private String funcCode;
    private String providerCode;
    private String entryKind;
    private String entryCode;
    private String versionId;
    private String packageDigest;
    private Boolean defaultEntry;
    private Integer sortOrder;
    private String updateBy;
    private Date updateTime;
}
