package cn.tolim.righthand.plugin.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.security.AesGcmCipher;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.channel.ChannelConfiguration;
import cn.tolim.righthand.domain.channel.ChannelConfigurationRepository;
import cn.tolim.righthand.domain.channel.ChannelModelConfiguration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class ChannelAdminService {

    private static final String SECRET_KEY = "channelSecretKey";

    private final ChannelConfigurationRepository repository;
    private final AesGcmCipher cipher;

    public ChannelAdminService(ChannelConfigurationRepository repository, AesGcmCipher cipher) {
        this.repository = Validate.notNull(repository, "repository");
        this.cipher = cipher;
    }

    public List<ChannelConfiguration> list() {
        return repository.list();
    }

    public ChannelConfiguration find(Id channelId) {
        Validate.notNull(channelId, "channelId");
        return repository.find(channelId)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, channelId.value()));
    }

    public ChannelConfiguration create(ChannelDraft draft) {
        Validate.notNull(draft, "draft");
        if (repository.findByName(draft.name()).isPresent()) {
            throw new BizException(CommunalErrorCode.CONFLICT, draft.name());
        }
        ChannelConfiguration created = new ChannelConfiguration(Id.generate(), draft.name(), draft.enabled(),
                draft.models().stream().map(model -> model(model, Optional.empty())).toList());
        repository.save(created);
        return created;
    }

    public ChannelConfiguration update(Id channelId, ChannelDraft draft) {
        Validate.notNull(channelId, "channelId");
        Validate.notNull(draft, "draft");
        ChannelConfiguration existing = find(channelId);
        if (!existing.name().equals(draft.name())) {
            Optional<ChannelConfiguration> renamed = repository.findByName(draft.name());
            if (renamed.isPresent() && !renamed.get().channelId().equals(channelId)) {
                throw new BizException(CommunalErrorCode.CONFLICT, draft.name());
            }
        }
        Map<String, String> knownSecrets = new LinkedHashMap<>();
        existing.models().forEach(model -> knownSecrets.put(model.modelId(), model.apiKeyCiphertext()));
        List<ChannelModelConfiguration> models = new ArrayList<>(draft.models().size());
        for (ModelDraft model : draft.models()) {
            models.add(model(model, Optional.ofNullable(knownSecrets.get(model.modelId()))));
        }
        ChannelConfiguration updated = new ChannelConfiguration(channelId, draft.name(), existing.enabled(), models);
        repository.save(updated);
        return updated;
    }

    public ChannelConfiguration setEnabled(Id channelId, boolean enabled) {
        ChannelConfiguration existing = find(channelId);
        ChannelConfiguration updated = new ChannelConfiguration(existing.channelId(), existing.name(), enabled,
                existing.models());
        repository.save(updated);
        return updated;
    }

    public void delete(Id channelId) {
        find(channelId);
        repository.delete(channelId);
    }

    private ChannelModelConfiguration model(ModelDraft model, Optional<String> knownCiphertext) {
        Validate.notNull(model, "model");
        Validate.notBlank(model.modelId(), "modelId");
        Validate.notNull(model.capability(), "capability");
        Validate.notBlank(model.baseUrl(), "baseUrl");
        return new ChannelModelConfiguration(model.modelId(), model.capability(), model.baseUrl(),
                secret(model, knownCiphertext));
    }

    private String secret(ModelDraft model, Optional<String> knownCiphertext) {
        if (model.apiKey() == null || model.apiKey().isBlank()) {
            return knownCiphertext.orElseThrow(() -> new BizException(CommunalErrorCode.INVALID_ARGUMENT,
                    "apiKey:" + model.modelId()));
        }
        if (cipher == null) {
            throw new BizException(CommunalErrorCode.SERVICE_UNAVAILABLE, SECRET_KEY);
        }
        return cipher.encrypt(model.apiKey());
    }

    public record ChannelDraft(String name, boolean enabled, List<ModelDraft> models) {

        public ChannelDraft {
            Validate.notBlank(name, "name");
            models = List.copyOf(Validate.notNull(models, "models"));
            Validate.isTrue(!models.isEmpty(), CommunalErrorCode.INVALID_ARGUMENT, "models");
        }
    }

    public record ModelDraft(String modelId, ChannelCapability capability, String baseUrl, String apiKey) {
    }
}
