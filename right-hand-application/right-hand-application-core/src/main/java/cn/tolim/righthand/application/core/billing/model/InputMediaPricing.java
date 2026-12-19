package cn.tolim.righthand.application.core.billing.model;

import java.math.BigDecimal;
import lombok.Data;

@Data
public class InputMediaPricing {

    private ImagePricing image;

    private VideoPricing video;

    @Data
    public static class ImagePricing {
        private BigDecimal unitPrice;
        private Integer freeCount;
        private Integer maxCount;
    }

    @Data
    public static class VideoPricing {
        private Boolean minimumOutputDuration;
        private BigDecimal unitPrice;
        private Integer maxSeconds;
        private Integer maxCount;
    }
}
