package cn.tolim.righthand.plugin.cuckoo4j;

import cn.tolim.cuckoo4j.contract.capability.CostProfile;
import cn.tolim.cuckoo4j.contract.capability.DistanceMetric;
import cn.tolim.cuckoo4j.contract.error.MediaProcessingException;
import cn.tolim.cuckoo4j.contract.error.NoCapableModelException;
import cn.tolim.cuckoo4j.contract.error.PlanningException;
import cn.tolim.cuckoo4j.contract.error.ProviderException;
import cn.tolim.cuckoo4j.contract.generation.EmbeddingVector;
import cn.tolim.cuckoo4j.contract.generation.GenerationUsage;
import cn.tolim.cuckoo4j.contract.generation.MediaArtifact;
import cn.tolim.cuckoo4j.contract.intent.MediaIntent;
import cn.tolim.cuckoo4j.contract.pipeline.PipelineResult;
import cn.tolim.cuckoo4j.contract.plan.CostEstimate;
import cn.tolim.cuckoo4j.core.Cuckoo4j;
import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.communal.money.TokenAmount;
import cn.tolim.righthand.domain.channel.ChannelCost;
import cn.tolim.righthand.domain.channel.ChannelRequest;
import cn.tolim.righthand.domain.channel.ChannelUsage;
import cn.tolim.righthand.domain.channel.GenerationArtifact;
import cn.tolim.righthand.domain.channel.TextVector;
import cn.tolim.righthand.plugin.PluginErrorCode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class Cuckoo4jSupport {

    private Cuckoo4jSupport() {
    }

    static PipelineResult execute(Cuckoo4j cuckoo, MediaIntent intent, ChannelCapability capability) {
        try {
            return cuckoo.execute(intent);
        } catch (NoCapableModelException exception) {
            throw new BizException(PluginErrorCode.NO_CAPABLE_MODEL, exception, capability.code());
        } catch (PlanningException exception) {
            throw new BizException(PluginErrorCode.PLANNING_FAILED, exception);
        } catch (ProviderException exception) {
            throw new BizException(PluginErrorCode.PROVIDER_FAILED, exception);
        } catch (MediaProcessingException exception) {
            throw new BizException(PluginErrorCode.MEDIA_PROCESSING_FAILED, exception);
        }
    }

    static ChannelCost cost(CostEstimate estimate) {
        return new ChannelCost(
                Money.of(estimate.baseline(), estimate.currency()),
                Money.of(estimate.actual(), estimate.currency()));
    }

    static ChannelUsage usage(GenerationUsage usage) {
        return new ChannelUsage(TokenAmount.of(usage.inputTokens()), TokenAmount.of(usage.outputTokens()));
    }

    static List<GenerationArtifact> artifacts(List<MediaArtifact> mediaArtifacts) {
        return mediaArtifacts.stream()
                .map(Cuckoo4jSupport::artifact)
                .toList();
    }

    static List<TextVector> textVectors(List<EmbeddingVector> vectors) {
        return vectors.stream()
                .map(vector -> new TextVector(vector.text(), doubles(vector.values())))
                .toList();
    }

    static Map<String, Object> metadata(PipelineResult result) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("providerTaskIds", result.providerTaskIds());
        metadata.put("degradationCount", result.degradations().size());
        return metadata;
    }

    static List<String> texts(ChannelRequest request) {
        Object raw = request.options().get("texts");
        if (raw == null) {
            return List.of(request.prompt());
        }
        if (!(raw instanceof List<?> items) || items.isEmpty()) {
            throw new BizException(PluginErrorCode.INVALID_OPTION, "texts");
        }
        List<String> texts = new ArrayList<>(items.size());
        for (Object item : items) {
            if (!(item instanceof String text) || text.isBlank()) {
                throw new BizException(PluginErrorCode.INVALID_OPTION, "texts");
            }
            texts.add(text);
        }
        return List.copyOf(texts);
    }

    static DistanceMetric metric(ChannelRequest request) {
        Object raw = request.options().get("metric");
        if (raw == null) {
            return DistanceMetric.COSINE;
        }
        try {
            return DistanceMetric.valueOf(raw.toString().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new BizException(PluginErrorCode.INVALID_OPTION, exception, "metric");
        }
    }

    static int intOption(ChannelRequest request, String key, int defaultValue, int min, int max) {
        Object raw = request.options().get(key);
        if (raw == null) {
            return defaultValue;
        }
        int value;
        if (raw instanceof Number number) {
            value = number.intValue();
        } else {
            try {
                value = Integer.parseInt(raw.toString());
            } catch (NumberFormatException exception) {
                throw new BizException(PluginErrorCode.INVALID_OPTION, exception, key);
            }
        }
        if (value < min || value > max) {
            throw new BizException(PluginErrorCode.INVALID_OPTION, key);
        }
        return value;
    }

    static String stringOption(ChannelRequest request, String key) {
        Object raw = request.options().get(key);
        if (raw == null || raw.toString().isBlank()) {
            throw new BizException(PluginErrorCode.INVALID_OPTION, key);
        }
        return raw.toString().strip();
    }

    static double doubleOption(ChannelRequest request, String key, double defaultValue, double min, double max) {
        Object raw = request.options().get(key);
        if (raw == null) {
            return defaultValue;
        }
        double value;
        if (raw instanceof Number number) {
            value = number.doubleValue();
        } else {
            try {
                value = Double.parseDouble(raw.toString());
            } catch (NumberFormatException exception) {
                throw new BizException(PluginErrorCode.INVALID_OPTION, exception, key);
            }
        }
        if (!Double.isFinite(value) || value < min || value > max) {
            throw new BizException(PluginErrorCode.INVALID_OPTION, key);
        }
        return value;
    }

    static boolean booleanOption(ChannelRequest request, String key, boolean defaultValue) {
        Object raw = request.options().get(key);
        if (raw == null) {
            return defaultValue;
        }
        if (raw instanceof Boolean value) {
            return value;
        }
        if ("true".equalsIgnoreCase(raw.toString())) {
            return true;
        }
        if ("false".equalsIgnoreCase(raw.toString())) {
            return false;
        }
        throw new BizException(PluginErrorCode.INVALID_OPTION, key);
    }

    private static GenerationArtifact artifact(MediaArtifact mediaArtifact) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("modality", mediaArtifact.modality().name());
        metadata.put("sizeBytes", mediaArtifact.sizeBytes());
        // Provider-published attributes such as the sha256 digest feed asset deduplication and checkpoints.
        metadata.putAll(mediaArtifact.attributes());
        mediaArtifact.duration().ifPresent(duration -> metadata.put("durationMillis", duration.toMillis()));
        mediaArtifact.resolution().ifPresent(resolution -> metadata.put("resolution", resolution.toString()));
        return new GenerationArtifact(mediaArtifact.location().toString(), mediaArtifact.mimeType(), metadata);
    }

    private static List<Double> doubles(float[] values) {
        List<Double> result = new ArrayList<>(values.length);
        for (float value : values) {
            result.add((double) value);
        }
        return result;
    }
}
