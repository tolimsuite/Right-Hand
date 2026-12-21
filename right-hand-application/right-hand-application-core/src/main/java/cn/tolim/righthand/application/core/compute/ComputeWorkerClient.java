package cn.tolim.righthand.application.core.compute;

import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.Flow;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

@Component
public class ComputeWorkerClient {
    private final SecureRandom random = new SecureRandom();

    public static String canonical(Object value) {
        return JSON.toJSONString(sorted(JSON.parse(JSON.toJSONString(value))));
    }

    private static Object sorted(Object value) {
        if (value instanceof Map<?, ?> map) {
            var result = new TreeMap<String, Object>();
            map.forEach((k, v) -> result.put(
                    String.valueOf(k),
                    "engines".equals(String.valueOf(k)) && v instanceof List<?> list
                            ? list.stream().map(String::valueOf).sorted().toList()
                            : sorted(v)));
            return result;
        }
        if (value instanceof List<?> list)
            return list.stream().map(ComputeWorkerClient::sorted).toList();
        return value;
    }

    public static String digest(Object value) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256")
                            .digest(canonical(value).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    public JSONObject call(String endpoint, String workerId, String secret, String path, Object body) {
        return call(endpoint, workerId, secret, path, body, null);
    }

    public JSONObject call(String endpoint, String workerId, String secret, String path, Object body, String tlsCaPem) {
        endpoint = ComputeNodeConfiguration.normalizeEndpoint(endpoint);
        if (!Set.of("/v1/configuration/apply", "/v1/configuration/status", "/v1/capabilities", "/v1/jobs/status")
                .contains(path))
            throw new IllegalArgumentException(Messages.get("error.application_core.compute.compute_worker_client.1"));
        byte[] key = Base64.getDecoder().decode(secret);
        try {
            long now = System.currentTimeMillis();
            byte[] nonce = new byte[24];
            random.nextBytes(nonce);
            String payload = canonical(body);
            if (payload.length() > 200000)
                throw new ServiceException(Messages.get("error.application_core.compute.compute_worker_client.2"), 400);
            var auth = new TreeMap<String, Object>();
            auth.put("protocol", "right-hand.scene-compute/1");
            auth.put("workerId", workerId);
            auth.put("issuedAt", now);
            auth.put("expiresAt", now + 60000);
            auth.put("nonce", HexFormat.of().formatHex(nonce));
            auth.put("method", "POST");
            auth.put("path", path);
            auth.put("digest", digest(body));
            byte[] canonical = canonical(auth).getBytes(StandardCharsets.UTF_8);
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            var request = HttpRequest.newBuilder(URI.create(endpoint + path))
                    .timeout(Duration.ofSeconds(10))
                    .header("content-type", "application/json")
                    .header(
                            "x-right-hand-compute-auth",
                            Base64.getUrlEncoder().withoutPadding().encodeToString(canonical))
                    .header("x-right-hand-compute-signature", HexFormat.of().formatHex(mac.doFinal(canonical)))
                    .POST(HttpRequest.BodyPublishers.ofString(payload))
                    .build();
            var future = ComputeTlsSupport.client(tlsCaPem).sendAsync(request, info -> new LimitedBody());
            HttpResponse<byte[]> response;
            try {
                response = future.get(10, TimeUnit.SECONDS);
            } finally {
                if (!future.isDone()) future.cancel(true);
            }
            if (response.statusCode() == 401 || response.statusCode() == 403)
                throw new ServiceException(Messages.get("error.application_core.compute.compute_worker_client.3"), 400);
            JSONObject data = JSON.parseObject(new String(response.body(), StandardCharsets.UTF_8));
            if (data == null
                    || !"right-hand.scene-compute/1".equals(data.getString("protocol"))
                    || !workerId.equals(data.getString("workerId")))
                throw new ServiceException(
                        Messages.get("error.application_core.compute.compute_node_probe_service.12"), 502);
            if (response.statusCode() != 200) {
                String code = data.getString("errorCode");
                throw new ServiceException(Messages.get("error.application_core.compute.compute_worker_client.4"), 409);
            }
            return data;
        } catch (ServiceException expected) {
            throw expected;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ServiceException(Messages.get("error.application_core.compute.compute_worker_client.5"), 503);
        } catch (Exception unavailable) {
            throw new ServiceException(
                    ComputeTlsSupport.connectionError(
                            unavailable, Messages.get("error.application_core.compute.compute_worker_client.6")),
                    503);
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    private static final class LimitedBody implements HttpResponse.BodySubscriber<byte[]> {
        private final CompletableFuture<byte[]> body = new CompletableFuture<>();
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private Flow.Subscription subscription;

        public CompletionStage<byte[]> getBody() {
            return body;
        }

        public void onSubscribe(Flow.Subscription value) {
            subscription = value;
            value.request(1);
        }

        public void onNext(List<ByteBuffer> items) {
            for (ByteBuffer item : items) {
                if (item.remaining() > 262144 - bytes.size()) {
                    subscription.cancel();
                    body.completeExceptionally(new IOException("COMPUTE_RESPONSE_LIMIT"));
                    return;
                }
                byte[] chunk = new byte[item.remaining()];
                item.get(chunk);
                bytes.writeBytes(chunk);
            }
            subscription.request(1);
        }

        public void onError(Throwable error) {
            body.completeExceptionally(error);
        }

        public void onComplete() {
            body.complete(bytes.toByteArray());
        }
    }
}
