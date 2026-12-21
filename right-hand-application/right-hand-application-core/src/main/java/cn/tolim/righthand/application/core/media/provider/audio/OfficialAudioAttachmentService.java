package cn.tolim.righthand.application.core.media.provider.audio;

import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.model.definition.ModelBusinessBindingService;
import cn.tolim.righthand.application.core.model.definition.ModelInvocationResolver;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class OfficialAudioAttachmentService {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final IAiModelConfigService configs;
    private final ModelBusinessBindingService bindings;
    private final ModelInvocationResolver invocations;
    private final OfficialAudioClientContract clientContracts;
    private final OfficialAudioContractRegistry contracts;
    private final OfficialAudioInputService inputs;
    private final OfficialAudioTransport transport;
    private final OfficialAudioResponseCodec codec;
    private final OfficialAudioResourceService resources;
    private final RedissonClient redis;

    public String prepare(
            String modelCode,
            String capabilityCode,
            String businessCode,
            String field,
            String trustedUrl,
            Long userId) {
        var config = configs.selectByModelCodeForUser(modelCode, userId, capabilityCode);
        if (config == null)
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.3"));
        String selected = bindings.capability(config.getId(), businessCode, capabilityCode);
        config = invocations.select(config, selected);
        var model = new RightHandAiModel();
        model.setModelType("audio");
        model.setRealModelCode(config.getRealModelCode());
        model.setCapabilityJson(config.getCapabilityJson());
        var display = clientContracts.describe(model);
        Object raw = display == null ? null : ((Map<?, ?>) display.get("files")).get(field);
        if (!(raw instanceof Map<?, ?> file) || !Boolean.TRUE.equals(file.get("prepareUpload")))
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_attachment_service.1"));
        String purpose = String.valueOf(file.get("purpose"));
        String key = "right-hand:official-audio:upload:"
                + cn.hutool.crypto.SecureUtil.sha256(
                        config.getProviderId() + ":" + userId + ":" + purpose + ":" + trustedUrl);
        var lock = redis.getLock(key + ":lock");
        boolean locked = false;
        try {
            locked = lock.tryLock(10, TimeUnit.SECONDS);
            if (!locked)
                throw new ServiceException(Messages.get(
                        "error.application_core.media.provider.audio.official_audio_attachment_service.2"));
            var cached = redis.<String>getBucket(key);
            String existing = cached.get();
            if (existing != null) return existing;
            var contract = contracts.contract("mureka.post.files_upload");
            var plan = new OfficialAudioContractRegistry.Plan(
                    "mureka.post.files_upload",
                    "mureka",
                    "POST",
                    contract.path("contentType").asText(),
                    "json",
                    false,
                    Map.of("file", trustedUrl, "purpose", purpose),
                    Map.of(),
                    Map.of());
            var request = new MediaAudioGenerateRequest();
            request.setUserId(userId);
            inputs.prepare(config, request, plan, true);
            config.setApiSuffix(contract.path("path").asText());
            var result = codec.submit(transport.submit(config, plan, contract), plan);
            if (result.getConfirmedFailureCode() != null)
                throw new ServiceException(
                        result.getSubmissionErrorMessage() == null
                                ? Messages.get(
                                        "error.application_core.media.provider.audio.official_audio_attachment_service.6")
                                : result.getSubmissionErrorMessage());
            if (result.getDirectText() == null)
                throw new ServiceException(Messages.get(
                        "error.application_core.media.provider.audio.official_audio_attachment_service.3"));
            String id = JSON.readTree(result.getDirectText()).path("id").asText("");
            if (id.isBlank())
                throw new ServiceException(Messages.get(
                        "error.application_core.media.provider.audio.official_audio_attachment_service.4"));
            resources.record(config, request, plan, result);
            cached.set(id, 10, TimeUnit.MINUTES);
            return id;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_attachment_service.5"));
        } catch (ServiceException rejected) {
            throw rejected;
        } catch (Exception invalid) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_attachment_service.6"));
        } finally {
            if (locked && lock.isHeldByCurrentThread()) lock.unlock();
        }
    }
}
