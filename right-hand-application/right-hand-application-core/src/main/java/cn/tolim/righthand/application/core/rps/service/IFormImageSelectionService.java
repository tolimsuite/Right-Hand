package cn.tolim.righthand.application.core.rps.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneFormImage;

public interface IFormImageSelectionService {
    void selectImage(Long imageId, Long userId);

    void unselectImage(Long imageId, Long userId);

    void saveGeneratedImage(RightHandRolePropSceneFormImage image, Long userId, boolean sceneSelectedByDefault);
}
