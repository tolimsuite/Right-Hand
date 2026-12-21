package cn.tolim.righthand.application.core.context;

import cn.tolim.righthand.support.i18n.Messages;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

public final class ConversationContextPolicy {
    private ConversationContextPolicy() {}

    public enum Kind {
        USER,
        CONFIRMED_INPUT,
        ASSISTANT,
        TOOL
    }

    public record Source(String sourceId, long sequence, Kind kind, String text) {
        public Source {
            if (sourceId == null || sourceId.isBlank() || sequence < 0 || kind == null || text == null)
                throw new IllegalArgumentException("CONTEXT_SOURCE_INVALID");
        }

        public boolean mandatory() {
            return kind == Kind.USER || kind == Kind.CONFIRMED_INPUT;
        }
    }

    public record Selection(List<Source> included, List<String> omittedSourceIds, long selectedTextBytes) {
        public Selection {
            included = List.copyOf(included);
            omittedSourceIds = List.copyOf(omittedSourceIds);
        }
    }

    public static Selection select(
            List<Source> sources, Set<String> requiredSourceIds, int recentOptionalCount, long textByteBudget) {
        if (sources == null || requiredSourceIds == null || recentOptionalCount < 0 || textByteBudget < 0)
            throw new IllegalArgumentException("CONTEXT_SELECTION_INVALID");
        var ordered = new ArrayList<>(sources);
        if (ordered.stream().anyMatch(java.util.Objects::isNull))
            throw new IllegalArgumentException("CONTEXT_SOURCE_INVALID");
        ordered.sort(Comparator.comparingLong(Source::sequence).thenComparing(Source::sourceId));
        var identities = new LinkedHashMap<String, Source>();
        for (Source source : ordered) {
            if (identities.putIfAbsent(source.sourceId(), source) != null)
                throw new IllegalArgumentException("CONTEXT_SOURCE_IDENTITY_COLLISION");
        }
        if (!identities.keySet().containsAll(requiredSourceIds))
            throw new IllegalArgumentException("CONTEXT_REQUIRED_SOURCE_UNAVAILABLE");

        Set<String> selected = new HashSet<>(requiredSourceIds);
        for (Source source : ordered) if (source.mandatory()) selected.add(source.sourceId());
        long used = 0;
        for (Source source : ordered) {
            if (!selected.contains(source.sourceId())) continue;
            long size = utf8Bytes(source);
            if (size > textByteBudget - used)
                throw cn.tolim.righthand.application.core.common.error.TaskErrorPresentation.fromCode(
                        cn.tolim.righthand.application.core.common.error.TaskErrorCode.USER_INPUT_TOO_LONG,
                        Messages.get("error.application_core.context.conversation_context_policy.1"));
            used += size;
        }
        int optional = 0;
        for (int i = ordered.size() - 1; i >= 0 && optional < recentOptionalCount; i--) {
            Source source = ordered.get(i);
            if (selected.contains(source.sourceId())) continue;
            long size = utf8Bytes(source);
            if (size > textByteBudget - used) continue;
            selected.add(source.sourceId());
            used += size;
            optional++;
        }
        List<Source> included = new ArrayList<>();
        List<String> omitted = new ArrayList<>();
        for (Source source : ordered) {
            if (selected.contains(source.sourceId())) included.add(source);
            else omitted.add(source.sourceId());
        }
        return new Selection(included, omitted, used);
    }

    private static int utf8Bytes(Source source) {
        return TextContentMetrics.measure(source.text()).utf8Bytes();
    }
}
