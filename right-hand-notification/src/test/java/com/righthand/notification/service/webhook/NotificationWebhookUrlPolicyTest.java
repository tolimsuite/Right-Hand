package com.righthand.notification.service.webhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.righthand.support.error.ValidationException;
import java.net.URI;
import org.junit.jupiter.api.Test;

class NotificationWebhookUrlPolicyTest {
    @Test
    void parseUrlAcceptsHttpAndHttpsWithHostAndNoUserInfoOrFragment() {
        NotificationWebhookUrlPolicy policy = new NotificationWebhookUrlPolicy("");

        URI https = policy.parseUrl("https://hooks.example.test:8443/notify?tenant=42");
        assertThat(https.getScheme()).isEqualTo("https");
        assertThat(https.getHost()).isEqualTo("hooks.example.test");
        assertThat(https.getPort()).isEqualTo(8443);
        assertThat(policy.parseUrl("http://127.0.0.1/hook").getHost()).isEqualTo("127.0.0.1");
    }

    @Test
    void parseUrlRejectsUnsupportedSchemesMissingHostsUserInfoFragmentsAndMalformedInput() {
        NotificationWebhookUrlPolicy policy = new NotificationWebhookUrlPolicy("");

        for (String invalid : new String[] {
                "ftp://hooks.example.test/hook",
                "file:///etc/passwd",
                "http:///hook",
                "http://user:secret@hooks.example.test/hook",
                "http://hooks.example.test/hook#fragment",
                "not a url"}) {
            assertThatThrownBy(() -> policy.parseUrl(invalid))
                    .isInstanceOf(ValidationException.class)
                    .hasMessageContaining("Webhook URL");
        }
    }

    @Test
    void emptyAllowlistAllowsAnyHost() {
        NotificationWebhookUrlPolicy policy = new NotificationWebhookUrlPolicy("");

        assertThat(policy.isAllowedHost("internal.example.test")).isTrue();
        assertThat(policy.isAllowedHost("127.0.0.1")).isTrue();
    }

    @Test
    void allowlistMatchesExactHostsAndLeadingDotSubdomainsOnly() {
        NotificationWebhookUrlPolicy policy = new NotificationWebhookUrlPolicy(" 127.0.0.1, .Hooks.Example.Test ");

        assertThat(policy.isAllowedHost("127.0.0.1")).isTrue();
        assertThat(policy.isAllowedHost("127.0.0.2")).isFalse();
        assertThat(policy.isAllowedHost("hooks.example.test")).isFalse();
        assertThat(policy.isAllowedHost("api.hooks.example.test")).isTrue();
        assertThat(policy.isAllowedHost("API.Hooks.Example.Test.")).isTrue();
        assertThat(policy.isAllowedHost("evilhooks.example.test")).isFalse();
        assertThat(policy.isAllowedHost(".hooks.example.test")).isFalse();
    }

    @Test
    void requireAllowedHostRejectsUnlistedHostWithStableCode() {
        NotificationWebhookUrlPolicy policy = new NotificationWebhookUrlPolicy("hooks.example.test");
        URI uri = URI.create("http://other.example.test/hook");

        assertThatThrownBy(() -> policy.requireAllowedHost(uri))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("not allowed");
    }

    @Test
    void blankAllowlistEntryFailsAtStartup() {
        assertThatThrownBy(() -> new NotificationWebhookUrlPolicy("hooks.example.test, ,other.example.test"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("webhook-allowed-hosts");
    }
}
