package cn.tolim.righthand.request.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record BillingCreditRequest(@NotBlank @Pattern(regexp = "\\d+(\\.\\d+)?") String amount,
                                   @NotBlank String currency,
                                   @NotBlank String reference) {
}
