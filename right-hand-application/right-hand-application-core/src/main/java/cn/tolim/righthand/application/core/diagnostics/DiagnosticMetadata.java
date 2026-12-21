package cn.tolim.righthand.application.core.diagnostics;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.tolim.righthand.application.core.upgrade.constant.UpgradeConfigKeys;
import cn.tolim.righthand.application.core.upgrade.util.ManifestSignatureVerifier;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import jakarta.annotation.PostConstruct;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.KeyFactory;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class DiagnosticMetadata {
    @Value("${right-hand.upgrade.manifest-public-key:}")
    private String publicKey;

    @Value("${right-hand.diagnostics.manifest-primary:}")
    private String primary;

    @Value(
            "${right-hand.diagnostics.manifest-secondary:https://raw.githubusercontent.com/gzxx-2025/aid-studio/master/release/latest.json}")
    private String secondary;

    @Value("${right-hand.diagnostics.manifest-cache-file:${user.home}/.right-hand-private/diagnostics-manifest.json}")
    private String cacheFile;

    private volatile JSONObject cache;
    private volatile long checkedAt;

    @PostConstruct
    void restore() {
        try {
            Path path = Path.of(cacheFile);
            if (Files.exists(path) && Files.size(path) <= 256 * 1024) {
                String raw = Files.readString(path, StandardCharsets.UTF_8);
                if (ManifestSignatureVerifier.verify(raw, publicKey)) {
                    JSONObject candidate = JSON.parseObject(raw).getJSONObject("diagnostics");
                    if (candidate != null && candidate.getLongValue("configRevision") > 0) cache = candidate;
                }
            }
        } catch (Exception ignored) {
        }
    }

    public synchronized JSONObject get() {
        return get(false);
    }

    public synchronized JSONObject get(boolean force) {
        long now = System.currentTimeMillis();
        if (!force && cache != null && now - checkedAt < 12 * 60 * 60 * 1000L && valid(cache)) return active(cache);
        if (!force && checkedAt > 0 && now - checkedAt < 60000)
            throw new IllegalStateException(Messages.get("error.application_core.diagnostics.diagnostic_metadata.1"));
        JSONObject newest = null;
        String newestRaw = null;
        for (String url :
                new String[] {primary.isBlank() ? UpgradeConfigKeys.DEFAULT_MANIFEST_URL : primary, secondary}) {
            if (!https(url)) continue;
            try (HttpResponse response =
                    HttpRequest.get(url).timeout(5000).setFollowRedirects(true).execute()) {
                String raw = response.body();
                if (!response.isOk()
                        || raw == null
                        || raw.length() > 256 * 1024
                        || !ManifestSignatureVerifier.verify(raw, publicKey)) continue;
                JSONObject candidate = JSON.parseObject(raw).getJSONObject("diagnostics");
                if (candidate != null
                        && valid(candidate)
                        && candidate.getLongValue("configRevision") > 0
                        && (cache == null
                                || candidate.getLongValue("configRevision") > cache.getLongValue("configRevision")
                                || candidate.getLongValue("configRevision") == cache.getLongValue("configRevision")
                                        && candidate.equals(cache))
                        && (newest == null
                                || candidate.getLongValue("configRevision") > newest.getLongValue("configRevision"))) {
                    newest = candidate;
                    newestRaw = raw;
                }
            } catch (Exception ignored) {
            }
        }
        checkedAt = now;
        if (newest != null) {
            cache = newest;
            persist(newestRaw);
        }
        if ((newest != null || !force) && valid(cache)) return active(cache);
        throw new IllegalStateException(Messages.get("error.application_core.diagnostics.diagnostic_metadata.2"));
    }

    private JSONObject active(JSONObject value) {
        if (!value.getBooleanValue("enabled"))
            throw new IllegalStateException(Messages.get("error.application_core.diagnostics.diagnostic_metadata.3"));
        return JSON.parseObject(value.toJSONString());
    }

    private void persist(String raw) {
        try {
            Path path = Path.of(cacheFile).toAbsolutePath();
            Files.createDirectories(path.getParent());
            Path temporary = Files.createTempFile(path.getParent(), "diagnostics-manifest-", ".tmp");
            try {
                Files.writeString(temporary, raw, StandardCharsets.UTF_8);
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (Exception ignored) {
        }
    }

    private boolean valid(JSONObject value) {
        try {
            if (value == null
                    || !value.containsKey("enabled")
                    || value.getIntValue("protocolVersion") != 1
                    || value.getLongValue("configRevision") < 1) return false;
            Instant now = Instant.now();
            if (!Instant.parse(value.getString("expiresAt")).isAfter(now)
                    || !Instant.parse(value.getString("rsaKeyExpiresAt")).isAfter(now)
                    || Instant.parse(value.getString("issuedAt")).isAfter(now.plusSeconds(300))) return false;
            URI origin = URI.create(value.getString("reportUrl"));
            for (String key :
                    new String[] {"reportUrl", "whitelistApplicationUrl", "accessStatusUrl", "supportVerificationUrl"
                    }) {
                String url = value.getString(key);
                URI uri = URI.create(url);
                if (!https(url)
                        || !origin.getHost().equalsIgnoreCase(uri.getHost())
                        || origin.getPort() != uri.getPort()
                        || uri.getUserInfo() != null
                        || uri.getFragment() != null) return false;
            }
            String pem = value.getString("rsaPublicKey")
                    .replace("-----BEGIN PUBLIC KEY-----", "")
                    .replace("-----END PUBLIC KEY-----", "")
                    .replaceAll("\\s", "");
            RSAPublicKey rsa = (RSAPublicKey) KeyFactory.getInstance("RSA")
                    .generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(pem)));
            return value.getString("rsaKeyId") != null && rsa.getModulus().bitLength() >= 3072;
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean https(String value) {
        return value != null && value.startsWith("https://");
    }
}
