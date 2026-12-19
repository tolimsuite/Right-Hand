package cn.tolim.righthand.application.core.rps.resolver;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public final class StoryboardPromptBatchAligner {
    public static final String FIELD_SHOT_KEY = "shotKey";

    private static final String SHOT_KEY_PREFIX = "SB-";

    private StoryboardPromptBatchAligner() {}

    public static String buildShotKey(Long storyboardId) {
        if (Objects.isNull(storyboardId) || storyboardId <= 0) {
            throw new IllegalArgumentException("storyboardId must be positive");
        }
        return SHOT_KEY_PREFIX + storyboardId;
    }

    public static AlignmentResult align(List<JsonNode> elements, List<Target> targets, String businessNoField) {
        if (targets == null || targets.isEmpty()) {
            return AlignmentResult.failure("empty_targets");
        }
        int actualSize = elements == null ? 0 : elements.size();
        if (actualSize != targets.size()) {
            return AlignmentResult.failure("count_mismatch: expected=" + targets.size() + ", actual=" + actualSize);
        }
        if (businessNoField == null || businessNoField.isBlank()) {
            return AlignmentResult.failure("business_field_missing");
        }

        Map<String, Integer> keyToIndex = new HashMap<>(targets.size());
        List<String> expectedBusinessNumbers = new ArrayList<>(targets.size());
        for (int index = 0; index < targets.size(); index++) {
            Target target = targets.get(index);
            if (Objects.isNull(target) || Objects.isNull(target.storyboardId())) {
                return AlignmentResult.failure("invalid_target: index=" + index);
            }
            String key = buildShotKey(target.storyboardId());
            if (Objects.nonNull(keyToIndex.put(key, index))) {
                return AlignmentResult.failure("duplicate_target_key: key=" + key);
            }
            expectedBusinessNumbers.add(normalizeBusinessNumber(target.businessNumber()));
        }

        List<JsonNode> aligned = new ArrayList<>(java.util.Collections.nCopies(targets.size(), null));
        for (int elementIndex = 0; elementIndex < elements.size(); elementIndex++) {
            JsonNode element = elements.get(elementIndex);
            if (Objects.isNull(element) || !element.isObject()) {
                return AlignmentResult.failure("invalid_element: index=" + elementIndex);
            }
            String key = normalizeShotKey(element.path(FIELD_SHOT_KEY).asText(""));
            if (key.isBlank()) {
                return AlignmentResult.failure("missing_shot_key: index=" + elementIndex);
            }
            Integer targetIndex = keyToIndex.get(key);
            if (Objects.isNull(targetIndex)) {
                return AlignmentResult.failure("unknown_shot_key: key=" + key);
            }
            if (Objects.nonNull(aligned.get(targetIndex))) {
                return AlignmentResult.failure("duplicate_shot_key: key=" + key);
            }
            if (!element.has(businessNoField)) {
                return AlignmentResult.failure("missing_business_number: key=" + key);
            }
            String expectedBusinessNumber = expectedBusinessNumbers.get(targetIndex);
            String returnedBusinessNumber =
                    normalizeBusinessNumber(element.path(businessNoField).asText(""));
            if (!Objects.equals(expectedBusinessNumber, returnedBusinessNumber)) {
                return AlignmentResult.failure("business_number_mismatch: key=" + key);
            }
            aligned.set(targetIndex, element);
        }

        if (aligned.stream().anyMatch(Objects::isNull)) {
            return AlignmentResult.failure("incomplete_alignment");
        }
        return AlignmentResult.success(aligned);
    }

    private static String normalizeShotKey(String raw) {
        return raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
    }

    private static String normalizeBusinessNumber(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        return raw.trim().replaceFirst("^0+(?=.)", "").toUpperCase(Locale.ROOT);
    }

    public record Target(Long storyboardId, String businessNumber) {}

    public record AlignmentResult(boolean valid, List<JsonNode> elements, String reason) {
        private static AlignmentResult success(List<JsonNode> elements) {
            return new AlignmentResult(true, List.copyOf(elements), "");
        }

        private static AlignmentResult failure(String reason) {
            return new AlignmentResult(false, List.of(), reason);
        }
    }
}
