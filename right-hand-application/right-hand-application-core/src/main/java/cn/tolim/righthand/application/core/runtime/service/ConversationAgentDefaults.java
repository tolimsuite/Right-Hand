package cn.tolim.righthand.application.core.runtime.service;

import cn.tolim.righthand.application.core.runtime.dto.RuntimeAgentRequests;
import cn.tolim.righthand.application.core.runtime.tool.ConversationHistoryRuntimeToolProvider;
import cn.tolim.righthand.application.core.runtime.tool.SharedContextRuntimeToolProvider;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.ArrayList;
import java.util.Objects;

public final class ConversationAgentDefaults {
    private ConversationAgentDefaults() {}

    public static void apply(RuntimeAgentRequests.DraftPayload draft) {
        apply(draft, false);
    }

    public static void apply(RuntimeAgentRequests.DraftPayload draft, boolean supportsPreparation) {
        if (!"ASSISTANT_LOOP".equals(draft.getExecutorType())) return;
        var bindings = draft.getToolBindings() == null
                ? new ArrayList<RuntimeAgentRequests.ToolBinding>()
                : new ArrayList<>(draft.getToolBindings());
        var legacy = ConversationHistoryRuntimeToolProvider.descriptor();
        bindings.removeIf(binding -> binding != null
                && legacy.code().equals(binding.getToolCode())
                && Objects.equals(legacy.contractVersion(), binding.getContractVersion())
                && Objects.equals(legacy.schemaDigest(), binding.getSchemaDigest()));
        if (bindings.stream()
                .noneMatch(binding -> binding != null
                        && SharedContextRuntimeToolProvider.isContextReaderCode(binding.getToolCode()))) {
            var descriptor =
                    cn.tolim.righthand.application.core.runtime.tool.SharedContextReadV2ToolProvider.descriptor();
            var binding = new RuntimeAgentRequests.ToolBinding();
            binding.setToolCode(descriptor.code());
            binding.setContractVersion(descriptor.contractVersion());
            binding.setSchemaDigest(descriptor.schemaDigest());
            bindings.add(binding);
        }
        draft.setToolBindings(bindings);
        if (supportsPreparation
                && bindings.stream()
                        .noneMatch(binding -> binding != null
                                && cn.tolim.righthand.application.core.runtime.tool
                                        .ContextPreparationRuntimeToolProvider.CODE
                                        .equals(binding.getToolCode()))) {
            var descriptor =
                    cn.tolim.righthand.application.core.runtime.tool.ContextPreparationRuntimeToolProvider.descriptor();
            var binding = new RuntimeAgentRequests.ToolBinding();
            binding.setToolCode(descriptor.code());
            binding.setContractVersion(descriptor.contractVersion());
            binding.setSchemaDigest(descriptor.schemaDigest());
            bindings.add(binding);
        }
    }

    public static void requireForPublication(RuntimeAgentRequests.DraftPayload draft) {
        requireForPublication(draft, false);
    }

    public static void requireForPublication(RuntimeAgentRequests.DraftPayload draft, boolean supportsPreparation) {
        if (!"ASSISTANT_LOOP".equals(draft.getExecutorType())) return;
        if (draft.getToolBindings() == null
                || draft.getToolBindings().stream().noneMatch(ConversationAgentDefaults::validContextBinding))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.conversation_agent_defaults.1"));
        var preparation =
                cn.tolim.righthand.application.core.runtime.tool.ContextPreparationRuntimeToolProvider.descriptor();
        var preparing = draft.getToolBindings().stream()
                .filter(binding -> binding != null && preparation.code().equals(binding.getToolCode()))
                .toList();
        if (!supportsPreparation && !preparing.isEmpty())
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.conversation_agent_defaults.2"));
        if (supportsPreparation
                && (preparing.size() != 1
                        || !preparation
                                .contractVersion()
                                .equals(preparing.get(0).getContractVersion())
                        || !preparation.schemaDigest().equals(preparing.get(0).getSchemaDigest())))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.conversation_agent_defaults.3"));
    }

    private static boolean validContextBinding(RuntimeAgentRequests.ToolBinding binding) {
        if (binding == null) return false;
        var descriptor = SharedContextRuntimeToolProvider.descriptorForCode(binding.getToolCode());
        return descriptor != null
                && Objects.equals(descriptor.contractVersion(), binding.getContractVersion())
                && Objects.equals(descriptor.schemaDigest(), binding.getSchemaDigest());
    }
}
