package cn.tolim.righthand.application.core.assistant.service;

import cn.hutool.cache.impl.LRUCache;
import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.assistant.artifact.domain.RightHandRuntimeArtifact;
import cn.tolim.righthand.application.core.assistant.artifact.dto.ArtifactRequests;
import cn.tolim.righthand.application.core.assistant.artifact.service.AssistantArtifactService;
import cn.tolim.righthand.application.core.media.service.VerifiedMediaMetadataService;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import jakarta.annotation.Resource;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Service;

@Service
public class AssistantMediaFactsService {
    @Resource
    private AssistantArtifactService artifacts;

    @Resource
    private VerifiedMediaMetadataService metadata;

    private final LRUCache<String, JSONObject> measurements = new LRUCache<>(256, TimeUnit.MINUTES.toMillis(5));

    public JSONObject imageFacts(Long userId, RightHandRuntimeArtifact artifact) {
        if (artifact == null || !"IMAGE".equals(artifact.getArtifactType())) return null;
        var request = new ArtifactRequests.Media();
        request.setArtifactId(artifact.getId());
        var media = artifacts.media(userId, request);
        if (media == null
                || !Objects.equals(String.valueOf(artifact.getId()), media.getArtifactId())
                || !Objects.equals(artifact.getContentHash(), media.getContentHash())
                || !"IMAGE".equals(media.getArtifactType()))
            throw new IllegalStateException("ASSISTANT_MEDIA_FACT_IDENTITY_INVALID");
        String key = userId + ":" + artifact.getId() + ":" + artifact.getContentHash() + ":"
                + SecureUtil.sha256(media.getResourceUrl());
        try {
            JSONObject facts = measurements.get(key, false, () -> inspect(media.getResourceUrl()));
            return JSON.parseObject(facts.toJSONString());
        } catch (RuntimeException unavailable) {
            if (Thread.currentThread().isInterrupted()) throw unavailable;
            return JSONObject.of(
                    "verificationStatus", "UNAVAILABLE", "reasonCode", "MEDIA_TECHNICAL_FACTS_UNAVAILABLE");
        }
    }

    private JSONObject inspect(String source) {
        var measured = metadata.inspect(source, "image");
        if (measured == null || measured.width() <= 0 || measured.height() <= 0 || measured.sizeBytes() <= 0)
            throw new IllegalStateException("MEDIA_DIMENSIONS_UNAVAILABLE");
        return JSONObject.of(
                "verificationStatus",
                "VERIFIED",
                "measurementKind",
                "STORED_MEDIA_BYTES",
                "width",
                measured.width(),
                "height",
                measured.height(),
                "fileSizeBytes",
                measured.sizeBytes());
    }
}
