package com.righthand.asset.service.audio;

import java.util.Locale;
import org.springframework.util.StringUtils;

final class AudioAssetSupport {
    private AudioAssetSupport() {
    }

    static String defaultTitle(String requested, String originalFileName) {
        if (StringUtils.hasText(requested)) {
            return requireTitle(requested.trim());
        }
        String fileName = originalFileName == null ? "" : originalFileName;
        int slash = Math.max(fileName.lastIndexOf('/'), fileName.lastIndexOf('\\'));
        if (slash >= 0) {
            fileName = fileName.substring(slash + 1);
        }
        int dot = fileName.lastIndexOf('.');
        if (dot > 0) {
            fileName = fileName.substring(0, dot);
        }
        fileName = fileName.trim();
        if (fileName.isEmpty()) {
            fileName = "audio";
        }
        if (fileName.length() > 200) {
            fileName = fileName.substring(0, 200);
        }
        return fileName;
    }

    static String requireTitle(String title) {
        if (!StringUtils.hasText(title) || title.trim().length() > 200) {
            throw new com.righthand.support.error.ValidationException(
                    "INVALID_AUDIO_TITLE", "Audio title must be 1 to 200 characters.");
        }
        return title.trim();
    }

    static String requireReferenceName(String name) {
        if (!StringUtils.hasText(name) || name.trim().length() > 128) {
            throw new com.righthand.support.error.ValidationException(
                    "INVALID_REFERENCE_AUDIO_NAME", "Reference audio name must be 1 to 128 characters.");
        }
        return name.trim();
    }

    static String formatOf(String contentType, String originalFileName) {
        String normalized = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        int separator = normalized.indexOf(';');
        if (separator >= 0) {
            normalized = normalized.substring(0, separator).trim();
        }
        return switch (normalized) {
            case "audio/mpeg" -> "mp3";
            case "audio/wav", "audio/x-wav" -> "wav";
            case "audio/mp4" -> "m4a";
            case "audio/ogg" -> "ogg";
            case "audio/aac" -> "aac";
            case "audio/flac" -> "flac";
            case "audio/webm" -> "webm";
            default -> extensionOf(originalFileName);
        };
    }

    static String extensionOf(String originalFileName) {
        if (originalFileName == null) {
            return null;
        }
        int dot = originalFileName.lastIndexOf('.');
        if (dot < 0 || dot == originalFileName.length() - 1) {
            return null;
        }
        String extension = originalFileName.substring(dot + 1).toLowerCase(Locale.ROOT);
        return extension.length() <= 16 ? extension : null;
    }

    static Long validateDuration(Long durationMs) {
        if (durationMs == null) {
            return null;
        }
        if (durationMs < 0 || durationMs > 24L * 60 * 60 * 1000) {
            throw new com.righthand.support.error.ValidationException(
                    "INVALID_AUDIO_DURATION", "durationMs must be between 0 and 86400000.");
        }
        return durationMs;
    }
}
