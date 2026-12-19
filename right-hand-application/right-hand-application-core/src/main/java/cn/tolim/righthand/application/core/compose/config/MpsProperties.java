package cn.tolim.righthand.application.core.compose.config;

import java.math.BigDecimal;
import lombok.Data;

@Data
public class MpsProperties {

    public static final String DEFAULT_FFMPEG_PATH = "/opt/right-hand-ffmpeg/current/ffmpeg";
    public static final String DEFAULT_FFPROBE_PATH = "/opt/right-hand-ffmpeg/current/ffprobe";
    public static final String DEFAULT_CJK_FONT_PATH = "/opt/right-hand-fonts/current/right-hand-cjk-font";

    private String processMode = "tencent-mps";

    private Boolean enabled = false;

    private String secretId;

    private String secretKey;

    private String region = "ap-guangzhou";

    private String tencentCallbackUrl;

    private int tencentMaxConcurrency = 5;

    private String aliyunAccessKeyId;

    private String aliyunAccessKeySecret;

    private String aliyunRegion = "cn-shanghai";

    private String aliyunCallbackUrl;

    private int aliyunMaxConcurrency = 5;

    private String ffmpegPath = defaultRuntimePath("RIGHT_HAND_FFMPEG_PATH", DEFAULT_FFMPEG_PATH);

    private String ffprobePath = defaultRuntimePath("RIGHT_HAND_FFPROBE_PATH", DEFAULT_FFPROBE_PATH);

    private String ffmpegTempDir;

    private int ffmpegTimeoutSeconds = 3600;

    private int ffmpegMaxConcurrency = 2;

    private int ffmpegThreads = 0;

    private String ffmpegFontFile = DEFAULT_CJK_FONT_PATH;

    private String outputBucket;

    private String outputRegion;

    private String outputDir = "/compose_result/";

    private String callbackUrl;

    private String outputResolution = "FHD";

    private String codec = "H.264";

    private String pricingTiers;

    private int creditRate = 100;

    private BigDecimal profitMultiplier = new BigDecimal("1.1");

    private BigDecimal localUnitPrice = BigDecimal.ZERO;

    private String subtitleFontSize = "5%";

    private int subtitleMaxChars = 10;

    private static String defaultRuntimePath(String environmentName, String fallback) {
        String value = System.getenv(environmentName);
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}
