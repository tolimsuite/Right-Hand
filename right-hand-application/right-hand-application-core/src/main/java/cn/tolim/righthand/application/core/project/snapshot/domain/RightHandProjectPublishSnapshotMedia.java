package cn.tolim.righthand.application.core.project.snapshot.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import lombok.Data;

@Data
@TableName("right_hand_project_publish_snapshot_media")
public class RightHandProjectPublishSnapshotMedia implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long snapshotId;
    private String mediaUrlHash;
    private String mediaUrl;
}
