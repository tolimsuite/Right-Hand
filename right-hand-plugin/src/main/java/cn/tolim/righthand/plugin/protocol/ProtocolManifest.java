package cn.tolim.righthand.plugin.protocol;

import cn.tolim.righthand.communal.validation.Validate;

import java.util.Comparator;
import java.util.regex.Pattern;

public record ProtocolManifest(String name, String version, String sha256Source, boolean enabled)
        implements Comparable<ProtocolManifest> {

    static final Pattern NAME_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9._-]{0,63}$");
    static final Pattern VERSION_PATTERN = Pattern
            .compile("^\\d{1,9}(\\.\\d{1,9}){0,3}(-[A-Za-z0-9]+(\\.[A-Za-z0-9]+)*)?$");
    static final Pattern SHA256_PATTERN = Pattern.compile("^[a-f0-9]{64}$");

    public static final Comparator<ProtocolManifest> LIST_ORDER = Comparator.comparing(ProtocolManifest::name)
            .thenComparing(ProtocolManifest::version, (left, right) -> compareVersions(right, left));

    public ProtocolManifest {
        Validate.matches(name, "name", NAME_PATTERN);
        Validate.matches(version, "version", VERSION_PATTERN);
        Validate.matches(sha256Source, "sha256Source", SHA256_PATTERN);
    }

    public ProtocolManifest withEnabled(boolean nextEnabled) {
        return new ProtocolManifest(name, version, sha256Source, nextEnabled);
    }

    @Override
    public int compareTo(ProtocolManifest other) {
        int byName = name.compareTo(other.name);
        return byName != 0 ? byName : compareVersions(version, other.version);
    }

    public static int compareVersions(String left, String right) {
        String[] leftCore = core(left).split("\\.");
        String[] rightCore = core(right).split("\\.");
        for (int index = 0; index < Math.max(leftCore.length, rightCore.length); index++) {
            int leftPart = index < leftCore.length ? Integer.parseInt(leftCore[index]) : 0;
            int rightPart = index < rightCore.length ? Integer.parseInt(rightCore[index]) : 0;
            int comparison = Integer.compare(leftPart, rightPart);
            if (comparison != 0) {
                return comparison;
            }
        }
        boolean leftQualified = left.indexOf('-') >= 0;
        boolean rightQualified = right.indexOf('-') >= 0;
        if (leftQualified && rightQualified) {
            return qualifier(left).compareTo(qualifier(right));
        }
        if (leftQualified) {
            return -1;
        }
        return rightQualified ? 1 : 0;
    }

    private static String core(String version) {
        int dash = version.indexOf('-');
        return dash < 0 ? version : version.substring(0, dash);
    }

    private static String qualifier(String version) {
        return version.substring(version.indexOf('-') + 1);
    }
}
