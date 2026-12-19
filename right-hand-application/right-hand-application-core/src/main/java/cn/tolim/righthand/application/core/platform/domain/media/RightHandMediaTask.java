package cn.tolim.righthand.application.core.platform.domain.media;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.io.Serial;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_media_task")
public class RightHandMediaTask extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 1L;

    @TableId(value = "id")
    private Long id;

    private String executionPermitToken;

    private Integer queryFailureCount;

    private Long userId;

    @TableField("project_id")
    private Long projectId;

    @TableField("episode_id")
    private Long episodeId;

    private String mediaType;

    private String protocol;

    private String modelName;

    @JsonIgnore
    @ToString.Exclude
    private String providerRouteSnapshotJson;

    private String prompt;

    private String requestHash;

    @TableField("idempotency_key")
    private String idempotencyKey;

    @ToString.Exclude
    private String requestJson;

    @ToString.Exclude
    private String responseJson;

    @TableField(exist = false)
    @JsonIgnore
    @ToString.Exclude
    private transient java.util.Map<String, Object> liveTextTurn;

    private String providerTaskId;

    private String status;

    private String billingStatus;

    private String billingTraceId;

    private java.math.BigDecimal frozenAmount;

    private String billingSnapshotJson;

    private java.math.BigDecimal actualCost;

    private String billingParamJson;

    private String textSettleStatus;

    @MediaUrl
    private String originUrl;

    @MediaUrl
    private String ossUrl;

    @TableField(value = "oss_pending", insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
    private Integer ossPending;

    private String resultText;

    private String errorMessage;

    @JsonIgnore
    private String errorDetailJson;

    private Integer retryCount;

    @TableField("callback_record_id")
    private Long callbackRecordId;

    @TableField("callback_category")
    private String callbackCategory;

    @TableField("batch_id")
    private String batchId;

    @TableField("biz_task_id")
    private Long bizTaskId;

    @TableField("biz_task_type")
    private String bizTaskType;

    @TableField("parent_task_id")
    private Long parentTaskId;

    @TableField("dispatch_mode")
    private String dispatchMode;

    @TableField("next_poll_time")
    private java.util.Date nextPollTime;

    @TableField("callback_deadline")
    private java.util.Date callbackDeadline;

    @TableField("schedule_snapshot_json")
    private String scheduleSnapshotJson;

    @TableField("upstream_accept_time")
    private java.util.Date upstreamAcceptTime;

    @TableField("last_progress_time")
    private java.util.Date lastProgressTime;

    @TableField("terminal_time")
    private java.util.Date terminalTime;

    @TableField("compose_batch_id")
    private String composeBatchId;

    @TableField("output_duration_seconds")
    private Long outputDurationSeconds;
}
