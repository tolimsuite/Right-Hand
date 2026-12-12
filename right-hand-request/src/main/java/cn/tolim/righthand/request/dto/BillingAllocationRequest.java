package cn.tolim.righthand.request.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record BillingAllocationRequest(@NotBlank @Pattern(regexp = "\\d+(\\.\\d+)?") String amount,
                                       @NotBlank String currency,
                                       @NotBlank @Size(max = 500) String reason,
                                       @NotBlank @Size(max = 128) String reference) {
}
