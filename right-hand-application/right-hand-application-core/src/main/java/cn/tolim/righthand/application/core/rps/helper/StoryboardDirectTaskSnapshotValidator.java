package cn.tolim.righthand.application.core.rps.helper;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.support.exception.ServiceException;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class StoryboardDirectTaskSnapshotValidator {
    private StoryboardDirectTaskSnapshotValidator() {}

    public static void validateScript(String currentScript, String expectedHash, String currentHash) {
        if (StrUtil.isBlank(currentScript)
                || StrUtil.isBlank(expectedHash)
                || !Objects.equals(expectedHash, currentHash)) {
            throw new ServiceException("剧本已变化，请重试");
        }
    }

    public static void validateSceneIds(List<Long> expectedIds, List<Long> actualIds) {
        if (CollectionUtil.isEmpty(expectedIds) || CollectionUtil.isEmpty(actualIds)) {
            throw new ServiceException("场景资产已变化");
        }
        Set<Long> expected = new HashSet<>(expectedIds);
        Set<Long> actual = new HashSet<>(actualIds);
        if (expected.size() != expectedIds.size() || !Objects.equals(expected, actual)) {
            throw new ServiceException("场景资产已变化");
        }
    }

    public static boolean usesSemanticCoverage(String snapshotVersion, String currentVersion) {
        if (StrUtil.isBlank(snapshotVersion)) {
            return false;
        }
        if (!Objects.equals(snapshotVersion, currentVersion)) {
            throw new ServiceException("任务版本不兼容");
        }
        return true;
    }
}
