package cn.tolim.righthand.application.core.assistant.creative.service;

import cn.tolim.righthand.application.core.assistant.artifact.vo.ArtifactRef;
import cn.tolim.righthand.application.core.assistant.creative.dto.CreativeMaterializationRequests;
import cn.tolim.righthand.application.core.assistant.creative.vo.CreativeViews;
import cn.tolim.righthand.application.core.runtime.assistant.RuntimeLease;

public interface CreativeArtifactMaterializer {
    ArtifactRef materializeText(
            CreativeMaterializationRequests.MaterializeText request, RuntimeLease runLease, RuntimeLease stepLease);

    CreativeViews.ReviewMaterialization materializeReview(
            CreativeMaterializationRequests.MaterializeReview request, RuntimeLease runLease, RuntimeLease stepLease);

    CreativeViews.MediaMaterialization materializeMedia(
            CreativeMaterializationRequests.MaterializeMedia request, RuntimeLease runLease, RuntimeLease stepLease);
}
