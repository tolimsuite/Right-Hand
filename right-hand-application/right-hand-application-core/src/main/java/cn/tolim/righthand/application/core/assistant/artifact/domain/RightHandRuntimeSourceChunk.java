package cn.tolim.righthand.application.core.assistant.artifact.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.util.Date;
import lombok.Data;

@Data
@TableName("right_hand_runtime_source_chunk")
public class RightHandRuntimeSourceChunk {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long sourceRevisionId;
    private Integer chunkIndex;
    private Integer charStart;
    private Integer charEnd;
    private Integer charCount;
    private Integer wordCount;
    private String locatorJson;
    private String contentText;
    private String contentHash;
    private String status;
    private String createBy;
    private Date createTime;
}
