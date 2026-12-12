package cn.tolim.righthand.request.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record OrderRequest(@NotEmpty List<@NotBlank String> itemIds) {
}
