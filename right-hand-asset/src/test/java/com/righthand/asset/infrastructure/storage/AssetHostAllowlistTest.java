package com.righthand.asset.infrastructure.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class AssetHostAllowlistTest {
    @Test
    void emptyAllowlistAllowsAnyHost() {
        AssetHostAllowlist allowlist = new AssetHostAllowlist(List.of());

        assertThat(allowlist.allows("any.example.test")).isTrue();
    }

    @Test
    void exactHostIsMatchedCaseInsensitively() {
        AssetHostAllowlist allowlist = new AssetHostAllowlist(List.of("CDN.Example.COM"));

        assertThat(allowlist.allows("cdn.example.com")).isTrue();
        assertThat(allowlist.allows("CDN.EXAMPLE.COM")).isTrue();
    }

    @Test
    void exactHostDoesNotMatchSubdomainsOrLookalikes() {
        AssetHostAllowlist allowlist = new AssetHostAllowlist(List.of("cdn.example.com"));

        assertThat(allowlist.allows("images.cdn.example.com")).isFalse();
        assertThat(allowlist.allows("cdn.example.com.evil.test")).isFalse();
        assertThat(allowlist.allows("evil-cdn.example.com")).isFalse();
        assertThat(allowlist.allows("example.com")).isFalse();
    }

    @Test
    void leadingDotSuffixMatchesSubdomainsCaseInsensitively() {
        AssetHostAllowlist allowlist = new AssetHostAllowlist(List.of(".Example.COM"));

        assertThat(allowlist.allows("images.example.com")).isTrue();
        assertThat(allowlist.allows("A.B.EXAMPLE.COM")).isTrue();
        assertThat(allowlist.allows("example.com")).isFalse();
        assertThat(allowlist.allows("notexample.com")).isFalse();
        assertThat(allowlist.allows("example.com.evil.test")).isFalse();
        assertThat(allowlist.allows("evil-example.com")).isFalse();
    }

    @Test
    void entriesAreTrimmedAndTrailingDotsAreIgnored() {
        AssetHostAllowlist allowlist = new AssetHostAllowlist(List.of("  Example.COM. "));

        assertThat(allowlist.allows("example.com.")).isTrue();
    }

    @Test
    void blankEntryIsRejectedAtStartup() {
        assertThatThrownBy(() -> new AssetHostAllowlist(List.of(" ")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("allowed-hosts");
        assertThatThrownBy(() -> new AssetHostAllowlist(List.of(".")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("allowed-hosts");
    }
}
