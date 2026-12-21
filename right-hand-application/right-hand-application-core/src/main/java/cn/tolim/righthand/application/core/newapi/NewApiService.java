package cn.tolim.righthand.application.core.newapi;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.impl.GenericOpenAiCompatibleTextProviderClient;
import cn.tolim.righthand.application.core.model.definition.ModelDefinitionService;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class NewApiService {
    private final IRightHandAiProviderService providers;
    private final NewApiClient client;
    private final NewApiModelCompiler compiler;
    private final IRightHandAiModelService models;
    private final ModelDefinitionService definitions;

    @jakarta.annotation.Resource(name = "genericOpenAiCompatibleTextProviderClient")
    private GenericOpenAiCompatibleTextProviderClient textClient;

    public record Group(String name, String description, BigDecimal ratio) {}

    public record Account(long userId, String username, String group, List<Group> groups) {}

    public record Token(
            long id,
            String name,
            String group,
            int status,
            long expiredTime,
            boolean unlimitedQuota,
            long remainQuota,
            boolean modelLimitsEnabled) {}

    public record TokenPage(List<Token> items, int total, int page) {}

    public record Model(String id, String owner, List<String> endpoints, JsonNode pricing) {}

    public record Catalog(
            String group,
            BigDecimal groupRatio,
            List<Model> models,
            String pricingVersion,
            List<NewApiModelCompiler.Preview> previews,
            BigDecimal usdToCny) {}

    public record Selection(String modelId, String fingerprint) {}

    public record ImportResult(List<Long> created, List<Long> existing) {}

    public RightHandAiProvider provider(Long id, boolean account) {
        RightHandAiProvider p = id == null ? null : providers.selectRightHandAiProviderById(id);
        if (p == null || !"NEW_API".equals(p.getIntegrationType())) {
            log.info(Messages.get("log.application_core.newapi.new_api_service.1", id));
            throw new ServiceException(Messages.get("error.application_core.newapi.new_api_service.1"));
        }
        if (account && !Boolean.TRUE.equals(p.getNewApiSystemTokenEnabled())) {
            log.info(Messages.get("log.application_core.newapi.new_api_service.2", id));
            throw new ServiceException(Messages.get("error.application_core.newapi.new_api_client.2"));
        }
        return p;
    }

    public Account account(Long id) {
        RightHandAiProvider p = provider(id, true);
        JsonNode user = client.get(p, "/api/user/self", true).path("data");
        long userId = user.path("id").asLong();
        if (userId <= 0) throw invalid(Messages.get("error.application_core.newapi.new_api_service.2"), id);
        p.setNewApiUserId(userId);
        List<Group> groups = groups(p);
        providers
                .lambdaUpdate()
                .eq(RightHandAiProvider::getId, id)
                .eq(RightHandAiProvider::getBaseUrl, p.getBaseUrl())
                .eq(RightHandAiProvider::getNewApiSystemTokenEnabled, true)
                .eq(RightHandAiProvider::getNewApiAccessToken, p.getNewApiAccessToken())
                .set(RightHandAiProvider::getNewApiUserId, userId)
                .update();
        return new Account(
                userId, user.path("username").asText(), user.path("group").asText(), groups);
    }

    private List<Group> groups(RightHandAiProvider p) {
        JsonNode root = client.get(p, "/api/user/self/groups", true).path("data");
        if (!root.isObject()) throw invalid(Messages.get("error.application_core.newapi.new_api_service.3"), p.getId());
        List<Group> result = new ArrayList<>();
        root.fields()
                .forEachRemaining(e -> result.add(new Group(
                        e.getKey(),
                        e.getValue().path("desc").asText(),
                        e.getValue().path("ratio").isNumber()
                                ? e.getValue().path("ratio").decimalValue()
                                : null)));
        return List.copyOf(result);
    }

    public TokenPage tokens(Long id, int page) {
        if (page < 1 || page > 10000)
            throw invalid(Messages.get("error.application_core.platform.service.support.model_reference_guard.3"), id);
        RightHandAiProvider p = provider(id, true);
        JsonNode data =
                client.get(p, "/api/token/?p=" + page + "&page_size=100", true).path("data");
        JsonNode items = data.isArray() ? data : data.path("items");
        if (!items.isArray()) throw invalid(Messages.get("error.application_core.newapi.new_api_service.4"), id);
        List<Token> result = new ArrayList<>();
        for (JsonNode t : items) result.add(token(t));
        return new TokenPage(
                List.copyOf(result),
                data.isArray() ? result.size() : data.path("total").asInt(),
                page);
    }

    private Token token(JsonNode t) {
        return new Token(
                t.path("id").asLong(),
                t.path("name").asText(),
                t.path("group").asText(),
                t.path("status").asInt(),
                t.path("expired_time").asLong(),
                t.path("unlimited_quota").asBoolean(),
                t.path("remain_quota").asLong(),
                t.path("model_limits_enabled").asBoolean());
    }

    @Transactional(rollbackFor = Exception.class)
    public void createAndBindToken(Long id, String group) {
        providers
                .list(Wrappers.<RightHandAiProvider>lambdaQuery()
                        .eq(RightHandAiProvider::getId, id)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandAiProvider p = provider(id, true);
        ensureGroupImmutable(p, group);
        requireGroup(p, group);
        String suffix;
        try {
            suffix = HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(group.getBytes(StandardCharsets.UTF_8)))
                    .substring(0, 12);
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw invalid(Messages.get("error.application_core.newapi.new_api_service.5"), id);
        }
        String name = "right-hand-" + id + "-" + suffix;
        Long tokenId = findDedicatedToken(p, name, group);
        if (tokenId == null) {
            client.post(
                    p,
                    "/api/token/",
                    Map.of(
                            "name",
                            name,
                            "group",
                            group,
                            "expired_time",
                            -1,
                            "unlimited_quota",
                            true,
                            "remain_quota",
                            0,
                            "model_limits_enabled",
                            false));
            tokenId = findDedicatedToken(p, name, group);
        }
        if (tokenId == null) throw invalid(Messages.get("error.application_core.newapi.new_api_service.6"), id);
        bindToken(id, tokenId, group);
    }

    private Long findDedicatedToken(RightHandAiProvider p, String name, String group) {
        JsonNode data = client.get(p, "/api/token/search?keyword=" + name + "&p=1&page_size=100", true)
                .path("data");
        JsonNode items = data.isArray() ? data : data.path("items");
        if (!items.isArray()) throw invalid(Messages.get("error.application_core.newapi.new_api_service.4"), p.getId());
        List<Long> found = new ArrayList<>();
        for (JsonNode item : items)
            if (name.equals(item.path("name").asText())
                    && group.equals(item.path("group").asText()))
                found.add(item.path("id").asLong());
        if (found.size() > 1) throw invalid(Messages.get("error.application_core.newapi.new_api_service.7"), p.getId());
        return found.isEmpty() ? null : found.get(0);
    }

    public void bindToken(Long id, long tokenId, String group) {
        RightHandAiProvider p = provider(id, true);
        ensureGroupImmutable(p, group);
        requireGroup(p, group);
        JsonNode data = client.get(p, "/api/token/" + tokenId, true).path("data");
        Token t = token(data);
        if (tokenId <= 0
                || t.id() != tokenId
                || t.status() != 1
                || !Objects.equals(t.group(), group)
                || (t.expiredTime() > 0 && t.expiredTime() <= System.currentTimeMillis() / 1000)
                || (!t.unlimitedQuota() && t.remainQuota() <= 0))
            throw invalid(Messages.get("error.application_core.newapi.new_api_service.8"), id);
        String key = client.post(p, "/api/token/" + tokenId + "/key", Map.of())
                .path("data")
                .path("key")
                .asText();
        if (StrUtil.isBlank(key) || key.contains("*") || key.length() > 4096)
            throw invalid(Messages.get("error.application_core.newapi.new_api_service.9"), id);
        List<String> configuredModels = models
                .list(Wrappers.<RightHandAiModel>lambdaQuery()
                        .eq(RightHandAiModel::getProviderId, id)
                        .eq(RightHandAiModel::getDelFlag, "0"))
                .stream()
                .map(RightHandAiModel::getRealModelCode)
                .filter(StrUtil::isNotBlank)
                .toList();
        if (!configuredModels.isEmpty()) {
            RightHandAiProvider proposed = new RightHandAiProvider();
            proposed.setId(id);
            proposed.setBaseUrl(p.getBaseUrl());
            proposed.setApiKey(key);
            JsonNode available = client.get(proposed, "/v1/models", false).path("data");
            if (!available.isArray())
                throw invalid(Messages.get("error.application_core.newapi.new_api_service.10"), id);
            Set<String> visible = new LinkedHashSet<>(available.findValuesAsText("id"));
            if (!visible.containsAll(configuredModels))
                throw invalid(Messages.get("error.application_core.newapi.new_api_service.11"), id);
        }
        boolean updated = providers
                .lambdaUpdate()
                .eq(RightHandAiProvider::getId, id)
                .eq(RightHandAiProvider::getBaseUrl, p.getBaseUrl())
                .eq(RightHandAiProvider::getNewApiSystemTokenEnabled, true)
                .eq(RightHandAiProvider::getNewApiAccessToken, p.getNewApiAccessToken())
                .set(RightHandAiProvider::getApiKey, key)
                .set(RightHandAiProvider::getNewApiTokenId, tokenId)
                .set(RightHandAiProvider::getNewApiGroup, group)
                .update();
        if (!updated) throw invalid(Messages.get("error.application_core.newapi.new_api_service.12"), id);
    }

    private void ensureGroupImmutable(RightHandAiProvider provider, String group) {
        Long id = provider.getId();
        if (StrUtil.isNotBlank(provider.getNewApiGroup())
                && !Objects.equals(group, provider.getNewApiGroup())
                && models.count(Wrappers.<RightHandAiModel>lambdaQuery()
                                .eq(RightHandAiModel::getProviderId, id)
                                .eq(RightHandAiModel::getDelFlag, "0"))
                        > 0) throw invalid(Messages.get("error.application_core.newapi.new_api_service.13"), id);
    }

    private Group requireGroup(RightHandAiProvider p, String group) {
        if (StrUtil.isBlank(group) || group.length() > 128)
            throw invalid(Messages.get("error.application_core.newapi.new_api_service.14"), p.getId());
        return groups(p).stream()
                .filter(g -> g.name().equals(group))
                .findFirst()
                .orElseThrow(
                        () -> invalid(Messages.get("error.application_core.newapi.new_api_service.15"), p.getId()));
    }

    public Catalog catalog(Long id, String group) {
        RightHandAiProvider p = provider(id, true);
        Group selected = requireGroup(p, group);
        JsonNode allowed = client.get(
                        p, "/api/user/models?group=" + URLEncoder.encode(group, StandardCharsets.UTF_8), true)
                .path("data");
        if (!allowed.isArray()) throw invalid(Messages.get("error.application_core.newapi.new_api_service.16"), id);
        Set<String> names = new LinkedHashSet<>();
        allowed.forEach(n -> {
            if (n.isTextual()) names.add(n.asText());
        });
        JsonNode pricing = client.getOptionalPricing(p);
        Map<String, JsonNode> prices = new LinkedHashMap<>();
        if (pricing != null) {
            JsonNode items = pricing.path("data");
            if (!items.isArray()) throw invalid(Messages.get("error.application_core.newapi.new_api_service.17"), id);
            for (JsonNode item : items) prices.put(item.path("model_name").asText(), item);
        }
        Map<String, JsonNode> callable = new LinkedHashMap<>();
        if (Objects.equals(group, p.getNewApiGroup()) && StrUtil.isNotBlank(p.getApiKey())) {
            JsonNode available = client.get(p, "/v1/models", false).path("data");
            if (!available.isArray())
                throw invalid(Messages.get("error.application_core.newapi.new_api_service.10"), id);
            available.forEach(n -> callable.put(n.path("id").asText(), n));
            names.retainAll(callable.keySet());
        }
        List<Model> result = new ArrayList<>();
        for (String name : names) {
            JsonNode price = prices.get(name);
            JsonNode model = callable.get(name);
            Set<String> endpoints = new LinkedHashSet<>();
            if (price != null) price.path("supported_endpoint_types").forEach(n -> endpoints.add(n.asText()));
            if (model != null) model.path("supported_endpoint_types").forEach(n -> endpoints.add(n.asText()));
            result.add(new Model(
                    name, model == null ? "" : model.path("owned_by").asText(), List.copyOf(endpoints), price));
        }
        JsonNode status = client.get(p, "/api/status", true).path("data");
        BigDecimal exchange = status.path("usd_exchange_rate").isNumber()
                ? status.path("usd_exchange_rate").decimalValue()
                : null;
        BigDecimal quota = status.path("quota_per_unit").isNumber()
                ? status.path("quota_per_unit").decimalValue()
                : null;
        List<NewApiModelCompiler.Preview> previews = result.stream()
                .map(item -> compiler.compile(id, item, selected.ratio(), exchange, quota))
                .toList();
        return new Catalog(
                group,
                selected.ratio(),
                List.copyOf(result),
                pricing == null ? "" : pricing.path("pricing_version").asText(),
                previews,
                exchange);
    }

    public void verifyManualModel(RightHandAiModel model) {
        RightHandAiProvider p = provider(model.getProviderId(), false);
        boolean text = "text".equals(model.getModelType())
                && "openai-compatible-text".equals(model.getProtocol())
                && "/v1/chat/completions".equals(model.getApiSuffix());
        boolean image = "image".equals(model.getModelType())
                && "newapi-image".equals(model.getProtocol())
                && "/v1/images/generations".equals(model.getApiSuffix());
        if ((!text && !image) || StrUtil.isBlank(model.getRealModelCode()) || StrUtil.isBlank(p.getApiKey()))
            throw invalid(Messages.get("error.application_core.newapi.new_api_service.18"), p.getId());
        JsonNode available = client.get(p, "/v1/models", false).path("data");
        if (!available.isArray() || !available.findValuesAsText("id").contains(model.getRealModelCode()))
            throw invalid(Messages.get("error.application_core.newapi.new_api_service.19"), p.getId());
        verifyGeneration(p, model);
    }

    @Transactional(rollbackFor = Exception.class)
    public ImportResult importModels(Long id, String group, List<Selection> selections, String operator) {
        if (selections == null
                || selections.isEmpty()
                || selections.size() > 20
                || selections.stream()
                        .anyMatch(s -> s == null || StrUtil.isBlank(s.modelId()) || StrUtil.isBlank(s.fingerprint()))
                || selections.stream().map(Selection::modelId).distinct().count() != selections.size())
            throw invalid(Messages.get("error.application_core.newapi.new_api_service.20"), id);
        RightHandAiProvider p = provider(id, true);
        if (!Objects.equals(group, p.getNewApiGroup())
                || p.getNewApiTokenId() == null
                || StrUtil.isBlank(p.getApiKey()))
            throw invalid(Messages.get("error.application_core.newapi.new_api_service.21"), id);
        Catalog latest = catalog(id, group);
        Map<String, NewApiModelCompiler.Preview> index = new LinkedHashMap<>();
        latest.previews().forEach(item -> index.put(item.modelId(), item));
        List<RightHandAiModel> candidates = new ArrayList<>();
        for (Selection selection : selections) {
            var preview = index.get(selection.modelId());
            if (preview == null
                    || preview.model() == null
                    || !preview.blockers().isEmpty()
                    || !Objects.equals(selection.fingerprint(), preview.fingerprint()))
                throw invalid(Messages.get("error.application_core.newapi.new_api_service.22"), id);
            candidates.add(preview.model());
        }
        for (RightHandAiModel candidate : candidates) {
            if (models.count(Wrappers.<RightHandAiModel>lambdaQuery()
                            .eq(RightHandAiModel::getProviderId, id)
                            .eq(RightHandAiModel::getRealModelCode, candidate.getRealModelCode())
                            .eq(RightHandAiModel::getDelFlag, "0"))
                    == 0) {
                verifyGeneration(p, candidate);
            }
        }
        RightHandAiProvider locked = providers
                .list(Wrappers.<RightHandAiProvider>lambdaQuery()
                        .eq(RightHandAiProvider::getId, id)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (locked == null
                || !Objects.equals(locked.getBaseUrl(), p.getBaseUrl())
                || !Objects.equals(locked.getApiKey(), p.getApiKey())
                || !Objects.equals(locked.getNewApiGroup(), group)
                || !Boolean.TRUE.equals(locked.getNewApiSystemTokenEnabled()))
            throw invalid(Messages.get("error.application_core.newapi.new_api_service.12"), id);
        List<Long> created = new ArrayList<>();
        List<Long> existing = new ArrayList<>();
        for (RightHandAiModel candidate : candidates) {
            RightHandAiModel old = models.getOne(Wrappers.<RightHandAiModel>lambdaQuery()
                    .eq(RightHandAiModel::getProviderId, id)
                    .eq(RightHandAiModel::getRealModelCode, candidate.getRealModelCode())
                    .eq(RightHandAiModel::getDelFlag, "0"));
            if (old != null) {
                existing.add(old.getId());
                continue;
            }
            candidate.setCreateBy(operator);
            definitions.save(candidate, true);
            created.add(candidate.getId());
        }
        return new ImportResult(List.copyOf(created), List.copyOf(existing));
    }

    private void verifyTextGeneration(RightHandAiProvider provider, RightHandAiModel model) {
        AiModelConfigVo config = new AiModelConfigVo();
        config.setProviderId(provider.getId());
        config.setProviderCode(provider.getProviderCode());
        config.setBaseUrl(provider.getBaseUrl());
        config.setApiKey(provider.getApiKey());
        config.setAuthHeader(provider.getAuthHeader());
        config.setAuthPrefix(provider.getAuthPrefix());
        config.setModelCode(model.getModelCode());
        config.setRealModelCode(model.getRealModelCode());
        config.setProtocol(model.getProtocol());
        config.setApiSuffix(model.getApiSuffix());
        config.setCapabilityJson(model.getCapabilityJson());
        MediaTextGenerateRequest request = new MediaTextGenerateRequest();
        request.setModelName(model.getModelCode());
        request.setPrompt("Reply with OK.");
        request.setOptions(Map.of("max_completion_tokens", 32));
        ProviderSubmitResult response = textClient.chatSync(config, request);
        if (response == null || StrUtil.isBlank(response.getDirectText()))
            throw invalid(
                    Messages.get("error.application_core.newapi.new_api_service.23", model.getRealModelCode()),
                    provider.getId());
    }

    private void verifyGeneration(RightHandAiProvider provider, RightHandAiModel model) {
        if ("image".equals(model.getModelType()) && "newapi-image".equals(model.getProtocol())) {
            JsonNode result = client.postModel(
                    provider,
                    "/v1/images/generations",
                    Map.of(
                            "model",
                            model.getRealModelCode(),
                            "prompt",
                            "A small blue dot on a white background",
                            "n",
                            1,
                            "size",
                            "1024x1024"));
            JsonNode images = result.path("data");
            if (!images.isArray()
                    || images.isEmpty()
                    || (images.get(0).path("b64_json").asText().isBlank()
                            && images.get(0).path("url").asText().isBlank()))
                throw invalid(Messages.get("error.application_core.newapi.new_api_service.24"), provider.getId());
            return;
        }
        verifyTextGeneration(provider, model);
    }

    private ServiceException invalid(String message, Long id) {
        log.info(Messages.get("log.application_core.newapi.new_api_service.3", id, message));
        return new ServiceException(message);
    }
}
