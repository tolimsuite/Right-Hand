package cn.tolim.righthand.domain.world;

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

class WorldSceneTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-12T00:00:00Z");
    private static final Instant UPDATED_AT = CREATED_AT.plusSeconds(60);

    @Test
    void buildsASceneWithItsDocumentAndAssociation() {
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("environment", Map.of("timeOfDay", "night"));
        Id storyboardSceneId = Id.generate();

        WorldScene scene = new WorldScene(Id.generate(), Id.generate(), "Rooftop", document, storyboardSceneId,
                CREATED_AT, CREATED_AT);

        assertEquals("Rooftop", scene.name());
        assertEquals(Map.of("environment", Map.of("timeOfDay", "night")), scene.sceneJson());
        assertEquals(storyboardSceneId, scene.storyboardSceneId());
    }

    @Test
    void copiesTheSceneJsonIntoAnUnmodifiableMap() {
        WorldScene scene = new WorldScene(Id.generate(), Id.generate(), "Rooftop", Map.of(), null, CREATED_AT,
                CREATED_AT);

        assertThrows(UnsupportedOperationException.class, () -> scene.sceneJson().put("camera", Map.of()));
    }

    @Test
    void revisedKeepsIdentityAndReplacesTheDocument() {
        WorldScene scene = new WorldScene(Id.generate(), Id.generate(), "Rooftop", Map.of(), Id.generate(),
                CREATED_AT, CREATED_AT);

        WorldScene revised = scene.revised("Street", Map.of("camera", Map.of("move", "dolly")), null,
                UPDATED_AT);

        assertEquals(scene.worldSceneId(), revised.worldSceneId());
        assertEquals(scene.canvasId(), revised.canvasId());
        assertEquals("Street", revised.name());
        assertEquals(Map.of("camera", Map.of("move", "dolly")), revised.sceneJson());
        assertNull(revised.storyboardSceneId());
        assertEquals(UPDATED_AT, revised.updatedAt());
    }

    @Test
    void rejectsBlankNamesAndOverlongNames() {
        Id canvasId = Id.generate();

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new WorldScene(Id.generate(), canvasId, " ", Map.of(), null, CREATED_AT, CREATED_AT))
                .errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new WorldScene(Id.generate(), canvasId, "n".repeat(WorldScene.MAX_NAME_LENGTH + 1), Map.of(),
                        null, CREATED_AT, CREATED_AT)).errorCode());
    }

    @Test
    void rejectsMissingDocumentsAndClockBackwards() {
        Id canvasId = Id.generate();

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new WorldScene(Id.generate(), canvasId, "Rooftop", null, null, CREATED_AT, CREATED_AT))
                .errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new WorldScene(Id.generate(), canvasId, "Rooftop", Map.of(), null, CREATED_AT,
                        CREATED_AT.minusSeconds(1))).errorCode());
    }
}
