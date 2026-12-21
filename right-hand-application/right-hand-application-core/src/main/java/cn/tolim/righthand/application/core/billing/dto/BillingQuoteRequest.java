package cn.tolim.righthand.application.core.billing.dto;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class BillingQuoteRequest {
    @NotBlank(message = "{validation.application_core.billing.dto.billing_quote_request.1}")
    @Pattern(
            regexp =
                    "MEDIA_(IMAGE|IMAGE_PRICING|VIDEO|TEXT|AUDIO)|ASSET_EXTRACT|FORM_(GENERATE|IMAGE|CARD_IMAGE|IMAGE_UPSCALE|EDIT_CHAT_IMAGE|MULTI_VIEW_IMAGE)|STORYBOARD_(SCRIPT|IMAGE|IMAGE_PROMPT|IMAGE_WITH_PROMPT|EDIT_IMAGE|IMAGE_UPSCALE|MULTI_VIEW_IMAGE|MULTI_GRID_IMAGE|VIDEO|VIDEO_IMAGE|VIDEO_GRID|VIDEO_EDGE|VIDEO_PROMPT|VIDEO_PROMPT_IMAGE|VIDEO_PROMPT_GRID|VIDEO_WITH_PROMPT|AUDIO|AUDIO_BATCH|LIP_SYNC|LIP_SYNC_BATCH)|TASK_RESUME",
            message = "{validation.application_core.billing.dto.billing_quote_request.2}")
    private String quoteType;

    @NotNull(message = "{validation.application_core.billing.dto.billing_quote_request.3}")
    private JsonNode payload;

    @Min(value = 1, message = "{validation.application_core.billing.dto.billing_quote_request.4}")
    @Max(value = 100, message = "{validation.application_core.billing.dto.billing_quote_request.5}")
    private Integer quantity = 1;
}
