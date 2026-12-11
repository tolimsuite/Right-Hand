package cn.tolim.righthand.domain.media;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.util.List;
import java.util.Objects;

public sealed interface VideoCompositionOperation {

    int MIN_CONCAT_INPUTS = 2;
    int MAX_CONCAT_INPUTS = 10;
    double MAX_SECONDS = 3600.0;

    List<Id> inputAssetIds();

    record Concat(List<Id> assetIds) implements VideoCompositionOperation {

        public Concat {
            Validate.notNull(assetIds, "assetIds");
            Validate.isTrue(assetIds.size() >= MIN_CONCAT_INPUTS && assetIds.size() <= MAX_CONCAT_INPUTS,
                    CommunalErrorCode.INVALID_ARGUMENT, "assetIds");
            Validate.isTrue(assetIds.stream().allMatch(Objects::nonNull),
                    CommunalErrorCode.INVALID_ARGUMENT, "assetIds");
            assetIds = List.copyOf(assetIds);
        }

        @Override
        public List<Id> inputAssetIds() {
            return assetIds;
        }
    }

    record Trim(Id assetId, double startSeconds, double endSeconds) implements VideoCompositionOperation {

        public Trim {
            Validate.notNull(assetId, "assetId");
            requireSeconds(startSeconds, "startSeconds");
            requireSeconds(endSeconds, "endSeconds");
            Validate.isTrue(endSeconds > startSeconds, CommunalErrorCode.INVALID_ARGUMENT, "endSeconds");
        }

        @Override
        public List<Id> inputAssetIds() {
            return List.of(assetId);
        }
    }

    record Frame(Id assetId, double frameAtSeconds) implements VideoCompositionOperation {

        public Frame {
            Validate.notNull(assetId, "assetId");
            requireSeconds(frameAtSeconds, "frameAtSeconds");
        }

        @Override
        public List<Id> inputAssetIds() {
            return List.of(assetId);
        }
    }

    private static void requireSeconds(double seconds, String name) {
        Validate.isTrue(Double.isFinite(seconds) && seconds >= 0.0 && seconds <= MAX_SECONDS,
                CommunalErrorCode.INVALID_ARGUMENT, name);
    }
}
