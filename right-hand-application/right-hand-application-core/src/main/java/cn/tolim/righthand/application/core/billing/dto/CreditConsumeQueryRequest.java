package cn.tolim.righthand.application.core.billing.dto;

import java.io.Serial;
import java.io.Serializable;
import lombok.Data;

@Data
public class CreditConsumeQueryRequest implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private Integer pageNum = 1;

    private Integer pageSize = 10;

    public int resolvePageNum() {
        return pageNum == null || pageNum < 1 ? 1 : pageNum;
    }

    public int resolvePageSize() {
        if (pageSize == null || pageSize < 1) {
            return 10;
        }
        return Math.min(pageSize, 100);
    }
}
