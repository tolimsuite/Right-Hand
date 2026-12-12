package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.world.WorldScene;
import cn.tolim.righthand.domain.world.WorldSceneRepository;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class InMemoryWorldSceneStore implements WorldSceneRepository {

    private final Map<Id, WorldScene> scenes = new LinkedHashMap<>();

    @Override
    public void save(WorldScene scene) {
        scenes.put(scene.worldSceneId(), scene);
    }

    @Override
    public void update(WorldScene scene) {
        scenes.put(scene.worldSceneId(), scene);
    }

    @Override
    public Optional<WorldScene> findById(Id canvasId, Id worldSceneId) {
        return Optional.ofNullable(scenes.get(worldSceneId))
                .filter(scene -> scene.canvasId().equals(canvasId));
    }

    @Override
    public List<WorldScene> findByCanvas(Id canvasId, int limit, int offset) {
        return scenes.values().stream()
                .filter(scene -> scene.canvasId().equals(canvasId))
                .sorted(Comparator.comparing(WorldScene::createdAt).reversed()
                        .thenComparing(scene -> scene.worldSceneId().value(), Comparator.reverseOrder()))
                .skip(offset)
                .limit(limit)
                .toList();
    }

    @Override
    public long countByCanvas(Id canvasId) {
        return scenes.values().stream().filter(scene -> scene.canvasId().equals(canvasId)).count();
    }

    @Override
    public boolean delete(Id canvasId, Id worldSceneId) {
        return findById(canvasId, worldSceneId).map(found -> {
            scenes.remove(worldSceneId);
            return true;
        }).orElse(false);
    }
}
