package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.storyboard.Storyboard;
import cn.tolim.righthand.domain.storyboard.StoryboardRepository;
import cn.tolim.righthand.domain.storyboard.StoryboardScene;
import cn.tolim.righthand.domain.storyboard.StoryboardShot;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

final class InMemoryStoryboardStore implements StoryboardRepository {

    private final Map<Id, Storyboard> storyboards = new LinkedHashMap<>();
    private final Map<Id, StoryboardScene> scenes = new LinkedHashMap<>();
    private final Map<Id, StoryboardShot> shots = new LinkedHashMap<>();

    @Override
    public void save(Storyboard storyboard) {
        storyboards.put(storyboard.storyboardId(), storyboard);
    }

    @Override
    public void update(Storyboard storyboard) {
        storyboards.put(storyboard.storyboardId(), storyboard);
    }

    @Override
    public Optional<Storyboard> findById(Id canvasId, Id storyboardId) {
        return Optional.ofNullable(storyboards.get(storyboardId))
                .filter(storyboard -> storyboard.canvasId().equals(canvasId));
    }

    @Override
    public List<Storyboard> findByCanvas(Id canvasId, int limit, int offset) {
        return storyboards.values().stream()
                .filter(storyboard -> storyboard.canvasId().equals(canvasId))
                .sorted(Comparator.comparing(Storyboard::createdAt).reversed()
                        .thenComparing(storyboard -> storyboard.storyboardId().value(), Comparator.reverseOrder()))
                .skip(offset)
                .limit(limit)
                .toList();
    }

    @Override
    public long countByCanvas(Id canvasId) {
        return storyboards.values().stream()
                .filter(storyboard -> storyboard.canvasId().equals(canvasId))
                .count();
    }

    @Override
    public boolean delete(Id canvasId, Id storyboardId) {
        if (findById(canvasId, storyboardId).isEmpty()) {
            return false;
        }
        storyboards.remove(storyboardId);
        Set<Id> sceneIds = scenes.values().stream()
                .filter(scene -> scene.storyboardId().equals(storyboardId))
                .map(StoryboardScene::sceneId)
                .collect(Collectors.toSet());
        sceneIds.forEach(scenes::remove);
        shots.values().removeIf(shot -> sceneIds.contains(shot.sceneId()));
        return true;
    }

    @Override
    public void saveScene(StoryboardScene scene) {
        scenes.put(scene.sceneId(), scene);
    }

    @Override
    public void updateScene(StoryboardScene scene) {
        scenes.put(scene.sceneId(), scene);
    }

    @Override
    public Optional<StoryboardScene> findSceneById(Id storyboardId, Id sceneId) {
        return Optional.ofNullable(scenes.get(sceneId))
                .filter(scene -> scene.storyboardId().equals(storyboardId));
    }

    @Override
    public List<StoryboardScene> findScenes(Id storyboardId) {
        return scenes.values().stream()
                .filter(scene -> scene.storyboardId().equals(storyboardId))
                .sorted(Comparator.comparingInt(StoryboardScene::ordinal)
                        .thenComparing(scene -> scene.sceneId().value()))
                .toList();
    }

    @Override
    public long countScenes(Id storyboardId) {
        return scenes.values().stream()
                .filter(scene -> scene.storyboardId().equals(storyboardId))
                .count();
    }

    @Override
    public int maxSceneOrdinal(Id storyboardId) {
        return scenes.values().stream()
                .filter(scene -> scene.storyboardId().equals(storyboardId))
                .mapToInt(StoryboardScene::ordinal)
                .max()
                .orElse(-1);
    }

    @Override
    public boolean deleteScene(Id storyboardId, Id sceneId) {
        if (findSceneById(storyboardId, sceneId).isEmpty()) {
            return false;
        }
        scenes.remove(sceneId);
        shots.values().removeIf(shot -> shot.sceneId().equals(sceneId));
        return true;
    }

    @Override
    public void updateSceneOrdinal(Id sceneId, int ordinal) {
        StoryboardScene scene = scenes.get(sceneId);
        scenes.put(sceneId, new StoryboardScene(scene.sceneId(), scene.storyboardId(), ordinal, scene.title(),
                scene.summary(), scene.shotJson(), scene.createdAt(), scene.updatedAt()));
    }

    @Override
    public Optional<Id> findSceneCanvasId(Id sceneId) {
        StoryboardScene scene = scenes.get(sceneId);
        if (scene == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(storyboards.get(scene.storyboardId())).map(Storyboard::canvasId);
    }

    @Override
    public void saveShot(StoryboardShot shot) {
        shots.put(shot.shotId(), shot);
    }

    @Override
    public void updateShot(StoryboardShot shot) {
        shots.put(shot.shotId(), shot);
    }

    @Override
    public Optional<StoryboardShot> findShotById(Id sceneId, Id shotId) {
        return Optional.ofNullable(shots.get(shotId)).filter(shot -> shot.sceneId().equals(sceneId));
    }

    @Override
    public List<StoryboardShot> findShots(Id sceneId) {
        return shots.values().stream()
                .filter(shot -> shot.sceneId().equals(sceneId))
                .sorted(Comparator.comparingInt(StoryboardShot::ordinal)
                        .thenComparing(shot -> shot.shotId().value()))
                .toList();
    }

    @Override
    public List<StoryboardShot> findShotsByStoryboard(Id storyboardId) {
        Set<Id> sceneIds = scenes.values().stream()
                .filter(scene -> scene.storyboardId().equals(storyboardId))
                .map(StoryboardScene::sceneId)
                .collect(Collectors.toSet());
        return shots.values().stream()
                .filter(shot -> sceneIds.contains(shot.sceneId()))
                .sorted(Comparator.comparingInt(StoryboardShot::ordinal)
                        .thenComparing(shot -> shot.shotId().value()))
                .toList();
    }

    @Override
    public long countShots(Id sceneId) {
        return shots.values().stream().filter(shot -> shot.sceneId().equals(sceneId)).count();
    }

    @Override
    public int maxShotOrdinal(Id sceneId) {
        return shots.values().stream()
                .filter(shot -> shot.sceneId().equals(sceneId))
                .mapToInt(StoryboardShot::ordinal)
                .max()
                .orElse(-1);
    }

    @Override
    public boolean deleteShot(Id sceneId, Id shotId) {
        return findShotById(sceneId, shotId).map(found -> {
            shots.remove(shotId);
            return true;
        }).orElse(false);
    }

    @Override
    public void updateShotOrdinal(Id shotId, int ordinal) {
        StoryboardShot shot = shots.get(shotId);
        shots.put(shotId, new StoryboardShot(shot.shotId(), shot.sceneId(), ordinal, shot.prompt(),
                shot.durationMs(), shot.referenceAssetId(), shot.referenceUri(), shot.status(),
                shot.createdAt(), shot.updatedAt()));
    }

    void seed(Storyboard storyboard) {
        storyboards.put(storyboard.storyboardId(), storyboard);
    }

    void seedScene(StoryboardScene scene) {
        scenes.put(scene.sceneId(), scene);
    }
}
