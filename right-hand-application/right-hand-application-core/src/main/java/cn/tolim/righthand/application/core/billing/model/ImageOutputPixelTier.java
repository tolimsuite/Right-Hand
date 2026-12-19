package cn.tolim.righthand.application.core.billing.model;

import java.math.BigDecimal;
import lombok.Data;

@Data
public class ImageOutputPixelTier {
    private Long maxPixels;
    private BigDecimal price;
}
