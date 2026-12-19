package cn.tolim.righthand.application.core.project.snapshot.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.util.Date;
import lombok.Data;

@Data
@TableName("right_hand_project_publish_snapshot")
public class RightHandProjectPublishSnapshot implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long projectId;
    private Long ownerUserId;
    private Integer revisionNo;
    private Integer schemaVersion;
    private String contentHash;
    private String snapshotJson;
    private Integer nodeCount;
    private Date createTime;
    private String createBy;
}
