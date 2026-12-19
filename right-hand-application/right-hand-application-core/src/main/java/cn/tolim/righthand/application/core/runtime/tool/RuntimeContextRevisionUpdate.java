package cn.tolim.righthand.application.core.runtime.tool;

import lombok.Data;

@Data
public class RuntimeContextRevisionUpdate {
    private String kind;
    private String objectId;
    private String oldRevision;
    private String newRevision;
    private String receiptId;
}
