package com.righthand.model.service.tokenhub;

import com.righthand.model.configuration.TokenHubModelProperties;
import com.righthand.support.error.DomainException;
import com.tencentcloudapi.common.Credential;
import com.tencentcloudapi.common.exception.TencentCloudSDKException;
import com.tencentcloudapi.common.profile.ClientProfile;
import com.tencentcloudapi.common.profile.HttpProfile;
import com.tencentcloudapi.tokenhub.v20260322.TokenhubClient;
import com.tencentcloudapi.tokenhub.v20260322.models.DescribeModelEndpointListRequest;
import com.tencentcloudapi.tokenhub.v20260322.models.DescribeModelEndpointListResponse;
import com.tencentcloudapi.tokenhub.v20260322.models.DescribeModelListRequest;
import com.tencentcloudapi.tokenhub.v20260322.models.DescribeModelListResponse;
import com.tencentcloudapi.tokenhub.v20260322.models.Model;
import com.tencentcloudapi.tokenhub.v20260322.models.ModelEndpointView;
import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class TokenHubSdkGateway {
    private static final int CATALOG_PAGE_SIZE = 100;
    private static final int MAX_ERROR_CODE_LENGTH = 80;
    private static final int MAX_ERROR_MESSAGE_LENGTH = 240;

    private final TokenHubModelProperties properties;
    private final Environment environment;

    public TokenHubSdkGateway(TokenHubModelProperties properties, Environment environment) {
        this.properties = properties;
        this.environment = environment;
    }

    public TokenHubModelPage describeModels(String modelType, long offset, int limit) {
        DescribeModelListRequest request = new DescribeModelListRequest();
        if (StringUtils.hasText(modelType)) {
            request.setModelTypes(new String[] {modelType});
        }
        request.setOffset(offset);
        request.setLimit((long) limit);
        TokenhubClient client = client();
        DescribeModelListResponse response = call(() -> client.DescribeModelList(request));
        if (response == null) {
            throw new DomainException(
                    "TOKENHUB_SDK_REQUEST_FAILED", "Tencent Cloud TokenHub returned an empty DescribeModelList response.");
        }
        Model[] models = response.getModelSet();
        List<TokenHubModelView> items = models == null
                ? List.of()
                : Arrays.stream(models).map(TokenHubSdkGateway::toModelView).toList();
        return new TokenHubModelPage(items, totalCount(response.getTotalCount(), items.size()));
    }

    public List<TokenHubModelView> describeAllModels(String modelType) {
        Map<String, TokenHubModelView> modelsById = new LinkedHashMap<>();
        long offset = 0;
        while (true) {
            TokenHubModelPage page = describeModels(modelType, offset, CATALOG_PAGE_SIZE);
            for (TokenHubModelView view : page.items()) {
                if (StringUtils.hasText(view.modelId())) {
                    modelsById.putIfAbsent(view.modelId(), view);
                }
            }
            offset += page.items().size();
            if (page.items().isEmpty()) {
                break;
            }
            if (page.total() > 0 ? offset >= page.total() : page.items().size() < CATALOG_PAGE_SIZE) {
                break;
            }
        }
        return new ArrayList<>(modelsById.values());
    }

    public TokenHubEndpointPage describeEndpoints(long offset, int limit) {
        DescribeModelEndpointListRequest request = new DescribeModelEndpointListRequest();
        request.setOffset(offset);
        request.setLimit((long) limit);
        TokenhubClient client = client();
        DescribeModelEndpointListResponse response = call(() -> client.DescribeModelEndpointList(request));
        if (response == null) {
            throw new DomainException(
                    "TOKENHUB_SDK_REQUEST_FAILED",
                    "Tencent Cloud TokenHub returned an empty DescribeModelEndpointList response.");
        }
        ModelEndpointView[] endpoints = response.getModelEndpointSet();
        List<TokenHubEndpointView> items = endpoints == null
                ? List.of()
                : Arrays.stream(endpoints).map(TokenHubSdkGateway::toEndpointView).toList();
        return new TokenHubEndpointPage(items, totalCount(response.getTotalCount(), items.size()));
    }

    private TokenhubClient client() {
        Credential credential = credential();
        ClientProfile profile = new ClientProfile();
        HttpProfile httpProfile = profile.getHttpProfile();
        int requestTimeoutSeconds = timeoutSeconds(properties.getRequestTimeoutMs());
        httpProfile.setReadTimeout(requestTimeoutSeconds);
        httpProfile.setWriteTimeout(requestTimeoutSeconds);
        httpProfile.setConnTimeout(timeoutSeconds(properties.getConnectTimeoutMs()));
        if (StringUtils.hasText(properties.getEndpoint())) {
            URI endpoint = URI.create(properties.getEndpoint().strip());
            if (endpoint.getScheme() == null || endpoint.getRawAuthority() == null) {
                throw new DomainException(
                        "TOKENHUB_SDK_NOT_CONFIGURED",
                        "right-hand.model.tokenhub.endpoint must be an absolute URL with a scheme and host.");
            }
            httpProfile.setProtocol(endpoint.getScheme() + "://");
            httpProfile.setEndpoint(endpoint.getRawAuthority());
        }
        return new TokenhubClient(credential, properties.getRegion().strip(), profile);
    }

    private Credential credential() {
        String secretId = requireEnvironment(properties.getSecretIdEnv());
        String secretKey = requireEnvironment(properties.getSecretKeyEnv());
        String sessionToken = optionalEnvironment(properties.getSessionTokenEnv());
        return sessionToken == null
                ? new Credential(secretId, secretKey)
                : new Credential(secretId, secretKey, sessionToken);
    }

    private String requireEnvironment(String envName) {
        String value = StringUtils.hasText(envName) ? environment.getProperty(envName) : null;
        if (!StringUtils.hasText(value)) {
            String name = StringUtils.hasText(envName) ? envName : "configured credential";
            throw new DomainException(
                    "TOKENHUB_SDK_NOT_CONFIGURED",
                    "Tencent Cloud TokenHub SDK credentials are not configured. Set the " + name
                            + " environment variable.");
        }
        return value.strip();
    }

    private String optionalEnvironment(String envName) {
        if (!StringUtils.hasText(envName)) {
            return null;
        }
        String value = environment.getProperty(envName);
        return StringUtils.hasText(value) ? value.strip() : null;
    }

    private <T> T call(SdkCall<T> call) {
        try {
            return call.invoke();
        } catch (TencentCloudSDKException exception) {
            throw translate(exception);
        }
    }

    private static DomainException translate(TencentCloudSDKException exception) {
        String errorCode = truncate(clean(exception.getErrorCode()), MAX_ERROR_CODE_LENGTH);
        String message = truncate(clean(exception.getMessage()), MAX_ERROR_MESSAGE_LENGTH);
        if (isAuthenticationFailure(errorCode, message)) {
            return new DomainException(
                    "TOKENHUB_SDK_AUTH_FAILED",
                    describe("Tencent Cloud TokenHub rejected the configured credentials", errorCode, message)
                            + " Verify that the credentials belong to the expected Tencent Cloud account and"
                            + " region; international-site SecretIds differ from mainland China credentials.",
                    exception);
        }
        return new DomainException(
                "TOKENHUB_SDK_REQUEST_FAILED",
                describe("Tencent Cloud TokenHub SDK request failed", errorCode, message),
                exception);
    }

    private static boolean isAuthenticationFailure(String errorCode, String message) {
        return errorCode.startsWith("AuthFailure")
                || errorCode.startsWith("UnauthorizedOperation")
                || errorCode.startsWith("InvalidCredential")
                || message.contains("response code is 401")
                || message.contains("response code is 403");
    }

    private static String describe(String base, String errorCode, String message) {
        StringBuilder description = new StringBuilder(base);
        if (!errorCode.isEmpty()) {
            description.append(" [").append(errorCode).append(']');
        }
        if (!message.isEmpty()) {
            description.append(": ").append(message);
        }
        return description.toString();
    }

    private static String clean(String value) {
        return value == null
                ? ""
                : value.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ').strip();
    }

    private static String truncate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength) + "...";
    }

    private static long totalCount(Long totalCount, int itemCount) {
        return totalCount == null ? itemCount : totalCount;
    }

    private static TokenHubModelView toModelView(Model model) {
        String modelType = model.getModelType();
        return new TokenHubModelView(
                model.getModelId(),
                model.getModelName(),
                model.getDisplayName(),
                modelType,
                model.getStatus(),
                model.getBrand(),
                model.getProvider(),
                model.getDescription(),
                suggestedCapability(modelType));
    }

    private static String suggestedCapability(String modelType) {
        if (!StringUtils.hasText(modelType)) {
            return null;
        }
        for (TokenHubModelType type : TokenHubModelType.values()) {
            if (type.name().equals(modelType)) {
                return type.suggestedCapability();
            }
        }
        return null;
    }

    private static TokenHubEndpointView toEndpointView(ModelEndpointView endpoint) {
        return new TokenHubEndpointView(
                endpoint.getEndpointId(),
                endpoint.getEndpointName(),
                endpoint.getModelId(),
                endpoint.getModelName(),
                endpoint.getStatus(),
                endpoint.getModelStatus(),
                endpoint.getServiceType(),
                endpoint.getChargeType(),
                endpoint.getPaymentEnabled(),
                endpoint.getModelChargeUnit(),
                endpoint.getStopReason(),
                endpoint.getRPM(),
                endpoint.getTPM());
    }

    private static int timeoutSeconds(long timeoutMs) {
        long seconds = Math.max(1L, (timeoutMs + 999L) / 1000L);
        return seconds > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) seconds;
    }

    @FunctionalInterface
    private interface SdkCall<T> {
        T invoke() throws TencentCloudSDKException;
    }
}
