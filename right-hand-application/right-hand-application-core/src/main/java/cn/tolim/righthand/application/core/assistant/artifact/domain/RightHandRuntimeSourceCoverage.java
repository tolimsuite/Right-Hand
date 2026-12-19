package cn.tolim.righthand.application.core.assistant.artifact.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_runtime_source_coverage")
public class RightHandRuntimeSourceCoverage extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long runId;
    private Long stepId;
    private Long sourceRevisionId;
    private Integer chunkIndex;
    private String purpose;
    private String coverageStatus;
    private Long evidenceArtifactId;
    private Long revision;
    private String notes;
    private String status;
    private String delFlag;
}
