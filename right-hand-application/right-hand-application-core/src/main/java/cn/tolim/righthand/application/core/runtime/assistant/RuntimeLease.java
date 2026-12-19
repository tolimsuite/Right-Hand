package cn.tolim.righthand.application.core.runtime.assistant;

import java.util.Date;
import lombok.Data;

@Data
public class RuntimeLease {
    private String owner;
    private Long fencingToken;
    private Date leaseUntil;
}
