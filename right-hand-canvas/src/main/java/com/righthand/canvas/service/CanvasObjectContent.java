package com.righthand.canvas.service;

import java.math.BigDecimal;

public record CanvasObjectContent(
        String title,
        String text,
        String prompt,
        Long assetId,
        BigDecimal x,
        BigDecimal y,
        BigDecimal width,
        BigDecimal height) {
}
