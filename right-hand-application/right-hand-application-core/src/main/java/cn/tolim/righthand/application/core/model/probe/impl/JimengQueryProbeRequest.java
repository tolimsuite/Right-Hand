package cn.tolim.righthand.application.core.model.probe.impl;

import com.alibaba.fastjson2.annotation.JSONField;
import lombok.Data;

@Data
public class JimengQueryProbeRequest {

    @JSONField(name = "req_key")
    private String reqKey;

    @JSONField(name = "task_id")
    private String taskId;
}
