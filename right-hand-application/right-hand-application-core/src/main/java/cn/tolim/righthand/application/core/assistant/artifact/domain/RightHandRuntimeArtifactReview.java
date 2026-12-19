package cn.tolim.righthand.application.core.assistant.artifact.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_runtime_artifact_review")
public class RightHandRuntimeArtifactReview extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long artifactId;
    private Long reviewArtifactId;
    private Long reviewerRunId;
    private Long reviewerStepId;
    private String verdict;
    private String severityCountsJson;
    private String contentHash;
    private String status;
    private String delFlag;
}
