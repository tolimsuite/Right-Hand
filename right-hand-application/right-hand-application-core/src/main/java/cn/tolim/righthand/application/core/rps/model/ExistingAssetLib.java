package cn.tolim.righthand.application.core.rps.model;

import cn.hutool.core.util.StrUtil;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

public class ExistingAssetLib {
    private final Set<String> characterNames = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    private final Set<String> propNames = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

    private final Map<String, List<String>> characterAliasMap = new HashMap<>();
    private final Map<String, List<String>> propAliasMap = new HashMap<>();

    private final Map<String, Long> sceneNameMap = new LinkedHashMap<>();

    private final Set<String> sceneNames = new LinkedHashSetCaseInsensitive();

    public void addCharacter(String name, List<String> aliases) {
        if (StrUtil.isNotBlank(name)) {
            characterNames.add(name);
            if (aliases != null && !aliases.isEmpty()) {
                characterAliasMap.put(name.toLowerCase(), aliases);
            }
        }
    }

    public void addScene(String sceneName, Long sceneId) {
        if (StrUtil.isBlank(sceneName) || Objects.isNull(sceneId)) {
            return;
        }
        sceneNameMap.putIfAbsent(sceneName.toLowerCase(), sceneId);
        sceneNames.add(sceneName);
    }

    public Long findSceneIdByName(String sceneName) {
        if (StrUtil.isBlank(sceneName)) {
            return null;
        }
        return sceneNameMap.get(sceneName.toLowerCase());
    }

    public void addProp(String name, List<String> aliases) {
        if (StrUtil.isNotBlank(name)) {
            propNames.add(name);
            if (aliases != null && !aliases.isEmpty()) {
                propAliasMap.put(name.toLowerCase(), aliases);
            }
        }
    }

    public Set<String> getCharacterNames() {
        return characterNames;
    }

    public Set<String> getSceneNames() {
        return sceneNames;
    }

    public Set<String> getPropNames() {
        return propNames;
    }

    public Map<String, List<String>> getCharacterAliasMap() {
        return characterAliasMap;
    }

    public Map<String, List<String>> getSceneAliasMap() {
        return Collections.emptyMap();
    }

    public Map<String, List<String>> getPropAliasMap() {
        return propAliasMap;
    }

    public Map<String, Long> getSceneNameMap() {
        return Collections.unmodifiableMap(sceneNameMap);
    }

    public String getCharacterNamesJoined() {
        return characterNames.isEmpty() ? "无" : String.join(", ", characterNames);
    }

    public String getSceneNamesJoined() {
        return sceneNames.isEmpty() ? "无" : String.join(", ", sceneNames);
    }

    public String getPropNamesJoined() {
        return propNames.isEmpty() ? "无" : String.join(", ", propNames);
    }

    private static final class LinkedHashSetCaseInsensitive extends LinkedHashSet<String> {
        private final Set<String> lowerSeen = new HashSet<>();

        @Override
        public boolean add(String e) {
            if (StrUtil.isBlank(e)) {
                return false;
            }
            String key = e.toLowerCase();
            if (!lowerSeen.add(key)) {
                return false;
            }
            return super.add(e);
        }
    }
}
