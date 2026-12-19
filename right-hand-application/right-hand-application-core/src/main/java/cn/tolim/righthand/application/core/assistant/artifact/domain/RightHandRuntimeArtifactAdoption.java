package cn.tolim.righthand.application.core.assistant.artifact.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_runtime_artifact_adoption")
public class RightHandRuntimeArtifactAdoption extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long userId;
    private Long sessionId;
    private Long artifactId;
    private String targetKind;
    private String targetObjectId;
    private String expectedTargetRevision;
    private String resultTargetRevision;
    private String clientRequestId;
    private String requestDigest;
    private String status;
    private String receiptJson;
    private String errorCode;
    private String delFlag;
}
