package cn.tolim.righthand.domain.storyboard;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StoryboardSceneTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-12T00:00:00Z");
    private static final Instant UPDATED_AT = CREATED_AT.plusSeconds(60);

    @Test
    void buildsASceneWithItsShotJsonAndSummary() {
        Map<String, Object> shotJson = new LinkedHashMap<>();
        shotJson.put("camera", Map.of("angle", "wide"));

        StoryboardScene scene = scene(shotJson);

        assertEquals(0, scene.ordinal());
        assertEquals("Scene A", scene.title());
        assertEquals("summary", scene.summary());
        assertEquals(Map.of("camera", Map.of("angle", "wide")), scene.shotJson());
        assertEquals(CREATED_AT, scene.createdAt());
    }

    @Test
    void copiesTheShotJsonIntoAnUnmodifiableMap() {
        StoryboardScene scene = scene(Map.of("camera", Map.of("angle", "wide")));

        assertThrows(UnsupportedOperationException.class, () -> scene.shotJson().put("lights", Map.of()));
    }

    @Test
    void revisedKeepsIdentityAndReplacesTheContent() {
        StoryboardScene scene = scene(Map.of());

        StoryboardScene revised = scene.revised("Scene B", null, Map.of("camera", Map.of("move", "pan")),
                UPDATED_AT);

        assertEquals(scene.sceneId(), revised.sceneId());
        assertEquals(scene.storyboardId(), revised.storyboardId());
        assertEquals(scene.ordinal(), revised.ordinal());
        assertEquals("Scene B", revised.title());
        assertNull(revised.summary());
        assertEquals(Map.of("camera", Map.of("move", "pan")), revised.shotJson());
        assertEquals(UPDATED_AT, revised.updatedAt());
    }

    @Test
    void rejectsNegativeOrdinalsBlankTitlesAndOverlongTexts() {
        Id storyboardId = Id.generate();

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new StoryboardScene(Id.generate(), storyboardId, -1, "Scene", null, Map.of(), CREATED_AT,
                        CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new StoryboardScene(Id.generate(), storyboardId, 0, " ", null, Map.of(), CREATED_AT,
                        CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new StoryboardScene(Id.generate(), storyboardId, 0,
                        "t".repeat(StoryboardScene.MAX_TITLE_LENGTH + 1), null, Map.of(), CREATED_AT, CREATED_AT))
                .errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new StoryboardScene(Id.generate(), storyboardId, 0, "Scene",
                        "s".repeat(StoryboardScene.MAX_SUMMARY_LENGTH + 1), Map.of(), CREATED_AT, CREATED_AT))
                .errorCode());
    }

    @Test
    void rejectsMissingShotJsonAndClockBackwards() {
        Id storyboardId = Id.generate();

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new StoryboardScene(Id.generate(), storyboardId, 0, "Scene", null, null, CREATED_AT,
                        CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new StoryboardScene(Id.generate(), storyboardId, 0, "Scene", null, Map.of(), CREATED_AT,
                        CREATED_AT.minusSeconds(1))).errorCode());
    }

    private static StoryboardScene scene(Map<String, Object> shotJson) {
        return new StoryboardScene(Id.generate(), Id.generate(), 0, "Scene A", "summary", shotJson, CREATED_AT,
                CREATED_AT);
    }
}
