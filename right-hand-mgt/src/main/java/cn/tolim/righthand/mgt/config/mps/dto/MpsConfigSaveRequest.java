package cn.tolim.righthand.mgt.config.mps.dto;

import java.math.BigDecimal;
import lombok.Data;

@Data
public class MpsConfigSaveRequest {

    private Boolean enabled;

    private String processMode;

    private String secretId;

    private String secretKey;

    private String region;

    private String tencentSecretId;
    private String tencentSecretKey;
    private String tencentRegion;
    private String tencentCallbackUrl;
    private Integer tencentMaxConcurrency;

    private String aliyunAccessKeyId;
    private String aliyunAccessKeySecret;
    private String aliyunRegion;
    private String aliyunCallbackUrl;
    private Integer aliyunMaxConcurrency;

    private String ffmpegPath;
    private String ffprobePath;
    private String ffmpegTempDir;
    private Integer ffmpegTimeoutSeconds;
    private Integer ffmpegMaxConcurrency;
    private Integer ffmpegThreads;
    private String ffmpegFontFile;

    private String outputBucket;

    private String outputRegion;

    private String outputDir;

    private String callbackUrl;

    private String outputResolution;

    private String codec;

    private String pricingTiers;

    private BigDecimal tencentPriceSd;
    private BigDecimal tencentPriceHd;
    private BigDecimal tencentPriceFhd;
    private BigDecimal tencentPrice2k;
    private BigDecimal tencentPrice4k;

    private BigDecimal aliyunPriceSd;
    private BigDecimal aliyunPriceHd;
    private BigDecimal aliyunPriceFhd;
    private BigDecimal aliyunPrice2k;
    private BigDecimal aliyunPrice4k;

    private BigDecimal localUnitPrice;

    private Integer creditRate;

    private BigDecimal profitMultiplier;
}
