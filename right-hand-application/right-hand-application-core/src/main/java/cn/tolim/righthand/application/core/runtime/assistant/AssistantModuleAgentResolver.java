package cn.tolim.righthand.application.core.runtime.assistant;

import java.util.Optional;

public interface AssistantModuleAgentResolver {
    AssistantLoopBinding requireActive(String moduleCode);

    AssistantLoopBinding requireActiveForToolPreparation(String moduleCode);

    ActiveReadiness inspectActiveReadiness(String moduleCode);

    Optional<AssistantLoopBinding> findAvailableActive(String moduleCode);

    AssistantLoopBinding requirePinned(String moduleCode, Long agentVersionId, String packageDigest);

    AssistantLoopBinding requirePinnedForPlanningPreparation(
            String moduleCode, Long agentVersionId, String packageDigest);

    AssistantLoopBinding requirePinnedForPackageRead(String moduleCode, Long agentVersionId, String packageDigest);

    boolean isAvailable(String moduleCode);

    final class PinnedBindingRejectedException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public PinnedBindingRejectedException() {
            super("Pinned Assistant Agent binding rejected");
        }
    }

    final class ActiveBindingRejectedException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public ActiveBindingRejectedException() {
            super("Active Assistant Agent binding rejected");
        }
    }

    record ActiveReadiness(AssistantLoopBinding binding, boolean executorAvailable) {
        public ActiveReadiness {
            if (binding == null && executorAvailable) {
                throw new IllegalArgumentException("Missing binding cannot have an executor");
            }
        }

        public static ActiveReadiness unavailable() {
            return new ActiveReadiness(null, false);
        }

        public boolean bindingAvailable() {
            return binding != null;
        }
    }
}
