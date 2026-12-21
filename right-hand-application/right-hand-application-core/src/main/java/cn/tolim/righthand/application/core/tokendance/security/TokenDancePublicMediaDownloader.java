package cn.tolim.righthand.application.core.tokendance.security;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.HashSet;
import java.util.Set;
import org.apache.http.Header;
import org.apache.http.HttpEntity;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.conn.DnsResolver;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;

public final class TokenDancePublicMediaDownloader {

    private static final int MAX_REDIRECTS = 3;
    private static final int MAX_AUDIO_BYTES = 96 * 1024 * 1024;

    private TokenDancePublicMediaDownloader() {}

    public static byte[] download(String originUrl, int connectionTimeoutMs, int readTimeoutMs) {
        return download(originUrl, connectionTimeoutMs, readTimeoutMs, MAX_AUDIO_BYTES);
    }

    public static byte[] download(String originUrl, int connectionTimeoutMs, int readTimeoutMs, int maxBytes) {
        if (maxBytes <= 0 || maxBytes > 384 * 1024 * 1024)
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.security.token_dance_public_media_downloader.1"));
        ValidatedTarget current = requirePublicHttpTarget(originUrl);
        Set<String> visited = new HashSet<>();
        int redirectCount = 0;
        while (true) {
            String requestUrl = current.uri().toASCIIString();
            if (!visited.add(requestUrl)) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.24"));
            }
            RequestConfig requestConfig = RequestConfig.custom()
                    .setConnectTimeout(connectionTimeoutMs)
                    .setSocketTimeout(readTimeoutMs)
                    .setConnectionRequestTimeout(connectionTimeoutMs)
                    .setRedirectsEnabled(false)
                    .build();
            HttpGet request = new HttpGet(current.uri());
            cn.tolim.righthand.application.core.media.provider.TextExecutionTransportScope.attach(request::abort);
            request.setConfig(requestConfig);
            request.setHeader("Accept-Encoding", "identity");
            DnsResolver pinnedResolver = pinnedResolver(current);
            try (CloseableHttpClient client = HttpClients.custom()
                            .setDnsResolver(pinnedResolver)
                            .disableRedirectHandling()
                            .disableAutomaticRetries()
                            .disableContentCompression()
                            .build();
                    CloseableHttpResponse response = client.execute(request)) {
                int status = response.getStatusLine().getStatusCode();
                if (isRedirectStatus(status)) {
                    if (redirectCount >= MAX_REDIRECTS) {
                        throw new ServiceException(Messages.get(
                                "error.application_core.media.service.impl.media_generation_service_impl.25"));
                    }
                    Header location = response.getFirstHeader("Location");
                    if (location == null || StrUtil.isBlank(location.getValue())) {
                        throw new ServiceException(Messages.get(
                                "error.application_core.media.service.impl.media_generation_service_impl.26"));
                    }
                    current = resolvePublicRedirect(current, location.getValue());
                    redirectCount++;
                    continue;
                }
                if (status < 200 || status >= 300) {
                    throw new ServiceException(Messages.get(
                            "error.application_core.tokendance.security.token_dance_public_media_downloader.2"));
                }
                HttpEntity entity = response.getEntity();
                if (entity == null) {
                    throw new ServiceException(Messages.get(
                            "error.application_core.tokendance.security.token_dance_public_media_downloader.3"));
                }
                if (entity.getContentLength() > maxBytes)
                    throw new ServiceException(Messages.get(
                            "error.application_core.tokendance.security.token_dance_public_media_downloader.4"));
                try (InputStream stream = entity.getContent()) {
                    return readBounded(stream, maxBytes);
                } catch (IOException ex) {
                    throw new ServiceException(Messages.get(
                            "error.application_core.tokendance.security.token_dance_public_media_downloader.2"));
                }
            } catch (IOException ex) {
                throw new ServiceException(Messages.get(
                        "error.application_core.tokendance.security.token_dance_public_media_downloader.2"));
            }
        }
    }

    static ValidatedTarget resolvePublicRedirect(ValidatedTarget current, String location) {
        try {
            return requirePublicHttpTarget(
                    current.uri().resolve(location.trim()).toString());
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.31"));
        }
    }

    static ValidatedTarget requirePublicHttpTarget(String value) {
        if (StrUtil.isBlank(value)) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.32"));
        }
        try {
            URI uri = URI.create(value.trim());
            String scheme = uri.getScheme();
            if (!("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                    || StrUtil.isBlank(uri.getHost())
                    || uri.getUserInfo() != null
                    || uri.getFragment() != null
                    || uri.getPort() == 0) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.32"));
            }
            InetAddress[] addresses = InetAddress.getAllByName(uri.getHost());
            if (addresses.length == 0) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.30"));
            }
            for (InetAddress address : addresses) {
                if (!isPublicAddress(address)) {
                    throw new ServiceException(
                            Messages.get("error.application_core.media.service.impl.media_generation_service_impl.30"));
                }
            }
            return new ValidatedTarget(uri, addresses.clone());
        } catch (UnknownHostException ex) {
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.security.token_dance_public_media_downloader.5"));
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.32"));
        }
    }

    static boolean isPublicAddress(InetAddress address) {
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isSiteLocalAddress()
                || address.isLinkLocalAddress()
                || address.isMulticastAddress()) {
            return false;
        }
        byte[] bytes = address.getAddress();
        if (address instanceof Inet4Address && bytes.length == 4) {
            int first = bytes[0] & 0xff;
            int second = bytes[1] & 0xff;
            int third = bytes[2] & 0xff;
            return first != 0
                    && first != 10
                    && first != 127
                    && !(first == 100 && second >= 64 && second <= 127)
                    && !(first == 169 && second == 254)
                    && !(first == 172 && second >= 16 && second <= 31)
                    && !(first == 192 && second == 0 && third == 0)
                    && !(first == 192 && second == 0 && third == 2)
                    && !(first == 192 && second == 88 && third == 99)
                    && !(first == 192 && second == 168)
                    && !(first == 198 && (second == 18 || second == 19))
                    && !(first == 198 && second == 51 && third == 100)
                    && !(first == 203 && second == 0 && third == 113)
                    && first < 224;
        }
        if (address instanceof Inet6Address && bytes.length == 16) {
            boolean globalUnicast = (bytes[0] & 0xe0) == 0x20;
            boolean documentation = (bytes[0] & 0xff) == 0x20
                    && (bytes[1] & 0xff) == 0x01
                    && (bytes[2] & 0xff) == 0x0d
                    && (bytes[3] & 0xff) == 0xb8;
            return globalUnicast && !documentation;
        }
        return false;
    }

    static byte[] readBounded(InputStream stream, int maxBytes) throws IOException {
        if (stream == null || maxBytes <= 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.security.token_dance_public_media_downloader.2"));
        }
        byte[] bytes = stream.readNBytes(maxBytes + 1);
        if (bytes.length == 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.security.token_dance_public_media_downloader.3"));
        }
        if (bytes.length > maxBytes) {
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.security.token_dance_public_media_downloader.4"));
        }
        return bytes;
    }

    private static void rejectOversizedContentLength(long value) {
        if (value > MAX_AUDIO_BYTES) {
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.security.token_dance_public_media_downloader.4"));
        }
    }

    private static boolean isRedirectStatus(int status) {
        return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
    }

    private static DnsResolver pinnedResolver(ValidatedTarget target) {
        String expectedHost = normalizeHost(target.uri().getHost());
        InetAddress[] pinned = target.addresses().clone();
        return requestedHost -> {
            if (!expectedHost.equalsIgnoreCase(normalizeHost(requestedHost))) {
                throw new UnknownHostException("unexpected host");
            }
            return pinned.clone();
        };
    }

    private static String normalizeHost(String host) {
        String value = StrUtil.trimToEmpty(host);
        return value.endsWith(".") ? value.substring(0, value.length() - 1) : value;
    }

    static record ValidatedTarget(URI uri, InetAddress[] addresses) {
        ValidatedTarget {
            addresses = addresses.clone();
        }

        @Override
        public InetAddress[] addresses() {
            return addresses.clone();
        }
    }
}
