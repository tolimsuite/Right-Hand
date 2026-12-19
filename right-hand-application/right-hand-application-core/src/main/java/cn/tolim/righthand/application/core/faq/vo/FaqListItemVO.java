package cn.tolim.righthand.application.core.faq.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.Date;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class FaqListItemVO {
    private Long id;

    private String title;

    private String category;

    private Integer sortOrder;

    private Long viewCount;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date publishTime;
}
