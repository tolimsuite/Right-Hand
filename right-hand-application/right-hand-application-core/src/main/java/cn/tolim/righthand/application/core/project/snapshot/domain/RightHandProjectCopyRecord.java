package cn.tolim.righthand.application.core.project.snapshot.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.util.Date;
import lombok.Data;

@Data
@TableName("right_hand_project_copy_record")
public class RightHandProjectCopyRecord implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long userId;
    private String requestId;
    private Long sourceProjectId;
    private Long sourceSnapshotId;
    private Long targetProjectId;
    private Date createTime;
}
