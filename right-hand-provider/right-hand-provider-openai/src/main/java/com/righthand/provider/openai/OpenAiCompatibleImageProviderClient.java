package com.righthand.provider.openai;

import com.righthand.provider.core.image.ImageProviderClient;
import com.righthand.provider.core.image.ImageProviderException;
import com.righthand.provider.core.image.ImageProviderRequest;
import com.righthand.provider.core.image.ImageProviderResult;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
public class OpenAiCompatibleImageProviderClient implements ImageProviderClient {
    public static final String PROTOCOL = "openai-compatible-image";

    private final RestClient restClient;

    public OpenAiCompatibleImageProviderClient() {
        this.restClient = RestClient.create();
    }

    @Override
    public String protocol() {
        return PROTOCOL;
    }

    @Override
    public ImageProviderResult generate(ImageProviderRequest request) {
        String endpoint = request.baseUrl().replaceAll("/+$", "") + "/images/generations";
        OpenAiImageRequest body = new OpenAiImageRequest(request.modelCode(), request.prompt(), 1, request.size());
        try {
            OpenAiImageResponse response = restClient.post()
                    .uri(endpoint)
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> {
                        if (StringUtils.hasText(request.apiKey())) {
                            headers.setBearerAuth(request.apiKey());
                        }
                    })
                    .body(body)
                    .retrieve()
                    .body(OpenAiImageResponse.class);
            if (response == null || response.data() == null || response.data().isEmpty()
                    || !StringUtils.hasText(response.data().getFirst().url())) {
                throw new ImageProviderException("PROVIDER_EMPTY_RESULT", "Image provider returned no image.");
            }
            return new ImageProviderResult(response.data().getFirst().url());
        } catch (RestClientException exception) {
            throw new ImageProviderException(
                    "PROVIDER_REQUEST_FAILED",
                    "Image provider request failed (" + failureDetail(exception) + ").",
                    exception,
                    isRetryable(exception));
        }
    }

    private static String failureDetail(RestClientException exception) {
        if (exception instanceof RestClientResponseException response) {
            return "HTTP " + response.getStatusCode().value();
        }
        return exception.getClass().getSimpleName();
    }

    private static boolean isRetryable(RestClientException exception) {
        if (exception instanceof RestClientResponseException response) {
            int status = response.getStatusCode().value();
            return status == 429 || status >= 500;
        }
        return exception instanceof ResourceAccessException;
    }

    record OpenAiImageRequest(String model, String prompt, int n, String size) {
    }

    record OpenAiImageResponse(List<OpenAiImageItem> data) {
    }

    record OpenAiImageItem(String url) {
    }
}
