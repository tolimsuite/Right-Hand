package com.righthand.provider.openai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.righthand.provider.core.media.MediaProviderClient;
import com.righthand.provider.core.media.MediaProviderException;
import com.righthand.provider.core.media.MediaProviderRequest;
import com.righthand.provider.core.media.MediaProviderResult;
import java.net.URI;
import java.time.Duration;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
public class OpenAiCompatibleMediaProviderClient implements MediaProviderClient {
    public static final String PROTOCOL = "http-media-generation";
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(30);

    private final RestClient restClient;

    public OpenAiCompatibleMediaProviderClient() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(CONNECT_TIMEOUT);
        requestFactory.setReadTimeout(READ_TIMEOUT);
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
    }

    @Override
    public String protocol() {
        return PROTOCOL;
    }

    @Override
    public MediaProviderResult generate(MediaProviderRequest request) {
        String endpoint = request.baseUrl().replaceAll("/+$", "") + "/media/generations";
        MediaGenerationRequest body = new MediaGenerationRequest(
                request.modelCode(), request.capability(), request.prompt(), request.size());
        try {
            MediaGenerationResponse response = restClient.post()
                    .uri(endpoint)
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> {
                        if (StringUtils.hasText(request.apiKey())) {
                            headers.setBearerAuth(request.apiKey());
                        }
                    })
                    .body(body)
                    .retrieve()
                    .body(MediaGenerationResponse.class);
            if (response == null || !StringUtils.hasText(response.url())) {
                throw new MediaProviderException(
                        "PROVIDER_EMPTY_RESULT", "Media provider returned no result URL.");
            }
            validateResultUrl(response.url());
            return new MediaProviderResult(response.url(), response.text(), response.metadata());
        } catch (RestClientResponseException exception) {
            throw httpFailure(exception);
        } catch (ResourceAccessException exception) {
            throw new MediaProviderException(
                    "PROVIDER_REQUEST_FAILED",
                    "Media provider request failed due to a network error.",
                    exception,
                    true);
        } catch (RestClientException exception) {
            throw new MediaProviderException(
                    "PROVIDER_RESPONSE_INVALID",
                    "Media provider returned an invalid response.",
                    exception);
        }
    }

    private static MediaProviderException httpFailure(RestClientResponseException exception) {
        int status = exception.getStatusCode().value();
        if (status == 429) {
            return new MediaProviderException(
                    "PROVIDER_RATE_LIMITED",
                    "Media provider rate limit exceeded (HTTP 429).",
                    exception,
                    true);
        }
        if (status >= 500) {
            return new MediaProviderException(
                    "PROVIDER_UNAVAILABLE",
                    "Media provider is unavailable (HTTP " + status + ").",
                    exception,
                    true);
        }
        return new MediaProviderException(
                "PROVIDER_REQUEST_REJECTED",
                "Media provider rejected the request (HTTP " + status + ").",
                exception);
    }

    private static void validateResultUrl(String url) {
        try {
            URI uri = URI.create(url);
            String scheme = uri.getScheme();
            boolean httpScheme = "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme);
            if (!httpScheme || !StringUtils.hasText(uri.getHost())) {
                throw invalidResultUrl();
            }
        } catch (IllegalArgumentException exception) {
            throw new MediaProviderException(
                    "PROVIDER_RESPONSE_INVALID",
                    "Media provider returned an invalid result URL.",
                    exception);
        }
    }

    private static MediaProviderException invalidResultUrl() {
        return new MediaProviderException(
                "PROVIDER_RESPONSE_INVALID", "Media provider returned an invalid result URL.");
    }

    record MediaGenerationRequest(String model, String capability, String prompt, String size) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record MediaGenerationResponse(String url, String text, Map<String, Object> metadata) {
    }
}
