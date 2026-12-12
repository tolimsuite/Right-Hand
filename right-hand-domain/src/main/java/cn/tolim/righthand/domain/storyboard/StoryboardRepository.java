package cn.tolim.righthand.domain.storyboard;

import cn.tolim.righthand.communal.id.Id;

import java.util.List;
import java.util.Optional;

public interface StoryboardRepository {

    void save(Storyboard storyboard);

    void update(Storyboard storyboard);

    Optional<Storyboard> findById(Id canvasId, Id storyboardId);

    List<Storyboard> findByCanvas(Id canvasId, int limit, int offset);

    long countByCanvas(Id canvasId);

    boolean delete(Id canvasId, Id storyboardId);

    void saveScene(StoryboardScene scene);

    void updateScene(StoryboardScene scene);

    Optional<StoryboardScene> findSceneById(Id storyboardId, Id sceneId);

    List<StoryboardScene> findScenes(Id storyboardId);

    long countScenes(Id storyboardId);

    int maxSceneOrdinal(Id storyboardId);

    boolean deleteScene(Id storyboardId, Id sceneId);

    void updateSceneOrdinal(Id sceneId, int ordinal);

    Optional<Id> findSceneCanvasId(Id sceneId);

    void saveShot(StoryboardShot shot);

    void updateShot(StoryboardShot shot);

    Optional<StoryboardShot> findShotById(Id sceneId, Id shotId);

    List<StoryboardShot> findShots(Id sceneId);

    List<StoryboardShot> findShotsByStoryboard(Id storyboardId);

    long countShots(Id sceneId);

    int maxShotOrdinal(Id sceneId);

    boolean deleteShot(Id sceneId, Id shotId);

    void updateShotOrdinal(Id shotId, int ordinal);
}
