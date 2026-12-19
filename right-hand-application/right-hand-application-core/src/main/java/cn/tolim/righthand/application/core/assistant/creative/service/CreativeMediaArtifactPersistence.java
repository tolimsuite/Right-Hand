package cn.tolim.righthand.application.core.assistant.creative.service;

import cn.tolim.righthand.application.core.assistant.artifact.vo.ArtifactRef;
import cn.tolim.righthand.application.core.assistant.creative.dto.CreativeMaterializationRequests;
import cn.tolim.righthand.application.core.runtime.assistant.RuntimeLease;
import java.util.List;

public interface CreativeMediaArtifactPersistence {
    List<ArtifactRef> materialize(
            CreativeMaterializationRequests.MaterializeMedia request, RuntimeLease runLease, RuntimeLease stepLease);
}
