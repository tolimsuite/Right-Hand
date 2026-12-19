package cn.tolim.righthand.application.core.tokendance.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.Date;
import lombok.Data;
import lombok.ToString;

public final class TokenDanceAccountModels {
    private TokenDanceAccountModels() {}

    @Data
    @Schema(name = "TokenDanceAuthorizationStartRequest", description = "API Key OAuth 授权发起参数")
    public static class AuthorizationStartRequest {
        @Schema(description = "授权模式：CALLBACK 或 HEADLESS", example = "CALLBACK")
        private String mode;

        @Schema(description = "可选 Key 名称，默认右手 AI，最多80字符；不改变固定 App URL 归因")
        private String keyName;

        @Schema(description = "后台生成的授权回调页面地址，回调模式必填")
        private String callbackUrl;
    }

    @Data
    @ToString(exclude = "code")
    @Schema(name = "TokenDanceAuthorizationCompleteRequest", description = "授权交换参数")
    public static class AuthorizationCompleteRequest {
        @Schema(description = "授权流程引用", requiredMode = Schema.RequiredMode.REQUIRED)
        private String authorizationRef;

        @Schema(description = "TokenDance 一次性授权码", requiredMode = Schema.RequiredMode.REQUIRED)
        private String code;
    }

    @Data
    @Schema(name = "TokenDanceAuthorizationView", description = "TokenDance OAuth 授权状态")
    public static class AuthorizationView {
        private String authorizationRef;
        private Long providerId;
        private String mode;
        private String status;
        private String authorizationUrl;
        private Integer credentialVersion;
        private String failureReason;

        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private Date expiresAt;

        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private Date exchangedAt;
    }

    @Data
    @Schema(name = "TokenDanceCredentialView", description = "TokenDance 凭证绑定状态")
    public static class CredentialView {
        private Long providerId;
        private boolean bound;
        private Integer credentialVersion;
        private String credentialHint;
        private String authorizedBy;

        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private Date authorizedAt;
    }

    @Data
    @Schema(name = "TokenDanceBalanceView", description = "TokenDance 官方账户余额")
    public static class BalanceView {
        private Long providerId;
        private Integer credentialVersion;
        private BigDecimal balance;
        private BigDecimal totalCredits;
        private BigDecimal creditsUsed;
        private String unit;
        private String sourceUnit;

        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private Date queriedAt;
    }
}
