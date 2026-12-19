package cn.tolim.righthand.application.core.media.constants;

import java.util.Set;

public final class MediaInternalOptionKeys {

    private MediaInternalOptionKeys() {}

    public static final String SBZ_IMAGE_GEN_CTX = "sbzImageGenCtx";

    public static final String SBZ_VIDEO_GEN_CTX = "sbzVideoGenCtx";

    public static final String REFERENCE_MANIFEST = "referenceManifest";

    public static final String REFERENCE_IMAGES = "referenceImages";

    public static final String FORCE_SINGLE = "force_single";

    public static final String EXPECTED_IMAGE_COUNT = "expectedImageCount";

    public static final String ESTIMATED_OUTPUT_CHARS = "estimatedOutputChars";

    public static final String MAX_OUTPUT_CHARS = "maxOutputChars";

    public static final String NORMALIZED_VIDEO_INPUTS = "normalizedVideoInputs";

    public static final String PARENT_EXECUTION_TRACE_ID = "parentExecutionTraceId";

    public static final String LOCAL_RECORD_ID = "localRecordId";

    private static final Set<String> KEYS = Set.of(
            SBZ_IMAGE_GEN_CTX,
            SBZ_VIDEO_GEN_CTX,
            REFERENCE_MANIFEST,
            REFERENCE_IMAGES,
            FORCE_SINGLE,
            EXPECTED_IMAGE_COUNT,
            ESTIMATED_OUTPUT_CHARS,
            MAX_OUTPUT_CHARS,
            NORMALIZED_VIDEO_INPUTS,
            PARENT_EXECUTION_TRACE_ID,
            LOCAL_RECORD_ID);

    public static boolean isInternal(String key) {
        return key != null && KEYS.contains(key);
    }
}
