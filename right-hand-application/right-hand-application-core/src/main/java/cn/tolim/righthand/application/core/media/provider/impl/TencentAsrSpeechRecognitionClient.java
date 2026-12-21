package cn.tolim.righthand.application.core.media.provider.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.tolim.righthand.application.core.compose.config.TencentAsrConfigManager;
import cn.tolim.righthand.application.core.compose.config.TencentAsrProperties;
import cn.tolim.righthand.application.core.compose.domain.TimedSubtitleCue;
import cn.tolim.righthand.application.core.media.dto.SpeechRecognitionResult;
import cn.tolim.righthand.application.core.media.provider.SpeechRecognitionClient;
import cn.tolim.righthand.communal.moderation.tencent.TencentCloudTc3Signer;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class TencentAsrSpeechRecognitionClient implements SpeechRecognitionClient {

    private static final String PROVIDER_CODE = "tencent_asr";
    private static final String ASR_HOST = "asr.tencentcloudapi.com";
    private static final String ASR_ENDPOINT = "https://asr.tencentcloudapi.com";
    private static final String ASR_SERVICE = "asr";
    private static final String ASR_VERSION = "2019-06-14";
    private static final String ACTION_CREATE_TASK = "CreateRecTask";
    private static final String ACTION_QUERY_TASK = "DescribeTaskStatus";
    private static final int RESPONSE_FORMAT_SUBTITLE = 3;
    private static final int SOURCE_TYPE_URL = 0;
    private static final int CHANNEL_SINGLE = 1;
    private static final int STATUS_WAITING = 0;
    private static final int STATUS_PROCESSING = 1;
    private static final int STATUS_SUCCEEDED = 2;
    private static final int STATUS_FAILED = 3;
    private static final int HTTP_TIMEOUT_MS = 30_000;
    private static final long POLL_INTERVAL_MS = 1_000L;
    private static final long RETRY_INTERVAL_MS = 500L;
    private static final long HEARTBEAT_INTERVAL_MS = 15_000L;
    private static final Pattern RESULT_LINE = Pattern.compile("\\[[^:]+:([0-9.]+),[^:]+:([0-9.]+)]\\s*(.+)");

    private final TencentAsrConfigManager configManager;

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
    }

    @Override
    public boolean isEnabled() {
        return configManager.isEnabled();
    }

    @Override
    public SpeechRecognitionResult recognize(String mediaUrl) {
        return recognize(mediaUrl, null);
    }

    @Override
    public SpeechRecognitionResult recognize(String mediaUrl, Runnable heartbeatCallback) {
        return recognizeInternal(mediaUrl, heartbeatCallback, true);
    }

    public SpeechRecognitionResult recognizeForTest(String mediaUrl) {
        return recognizeInternal(mediaUrl, null, false);
    }

    private SpeechRecognitionResult recognizeInternal(
            String mediaUrl, Runnable heartbeatCallback, boolean requireEnabled) {
        if (StrUtil.isBlank(mediaUrl)) {
            log.error(Messages.get("log.application_core.media.provider.impl.tencent_asr_speech_recognition_client.1"));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.tencent_asr_speech_recognition_client.1"));
        }
        TencentAsrProperties properties = configManager.getProperties();
        if (requireEnabled && !configManager.isConfigured()) {
            log.error(Messages.get("log.application_core.media.provider.impl.tencent_asr_speech_recognition_client.2"));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.tencent_asr_speech_recognition_client.2"));
        }
        if (!requireEnabled
                && (StrUtil.isBlank(properties.getSecretId()) || StrUtil.isBlank(properties.getSecretKey()))) {
            log.error(
                    Messages.get("log.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.4"));
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.4"));
        }
        RuntimeException lastFailure = null;
        for (int attempt = 1; attempt <= properties.getMaxAttempts(); attempt++) {
            try {
                runHeartbeat(heartbeatCallback);
                String taskId = createTask(mediaUrl, properties);
                return waitForResult(taskId, properties, heartbeatCallback);
            } catch (RuntimeException ex) {
                lastFailure = ex;
                log.error(Messages.get(
                        "log.application_core.media.provider.impl.tencent_asr_speech_recognition_client.3",
                        attempt,
                        properties.getMaxAttempts(),
                        ex.getMessage()));
                if (attempt < properties.getMaxAttempts()) {
                    sleep(RETRY_INTERVAL_MS);
                }
            }
        }
        throw Objects.nonNull(lastFailure)
                ? lastFailure
                : new ServiceException(Messages.get(
                        "error.application_core.media.provider.impl.tencent_asr_speech_recognition_client.3"));
    }

    private String createTask(String mediaUrl, TencentAsrProperties properties) {
        JSONObject payload = new JSONObject();
        payload.put("EngineModelType", properties.getEngineModelType());
        payload.put("ChannelNum", CHANNEL_SINGLE);
        payload.put("ResTextFormat", RESPONSE_FORMAT_SUBTITLE);
        payload.put("SourceType", SOURCE_TYPE_URL);
        payload.put("Url", mediaUrl);
        payload.put("SpeakerDiarization", properties.getSpeakerDiarization());
        if (properties.getSpeakerDiarization() > 0) {
            payload.put("SpeakerNumber", 0);
        }
        payload.put("SentenceMaxLength", properties.getSentenceMaxLength());
        if (StrUtil.isNotBlank(properties.getHotwordId())) {
            payload.put("HotwordId", properties.getHotwordId());
        }
        if (StrUtil.isNotBlank(properties.getHotwordList())) {
            payload.put("HotwordList", properties.getHotwordList());
        }
        JSONObject response = responseData(doRequest(ACTION_CREATE_TASK, payload.toJSONString(), properties));
        String taskId = response.getString("TaskId");
        if (StrUtil.isBlank(taskId)) {
            log.error(Messages.get("log.application_core.media.provider.impl.tencent_asr_speech_recognition_client.4"));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.tencent_asr_speech_recognition_client.4"));
        }
        return taskId;
    }

    private SpeechRecognitionResult waitForResult(
            String taskId, TencentAsrProperties properties, Runnable heartbeatCallback) {
        long deadline = System.nanoTime() + properties.getTimeoutSeconds() * 1_000_000_000L;
        long nextHeartbeat = 0L;
        while (System.nanoTime() < deadline) {
            long now = System.nanoTime();
            if (now >= nextHeartbeat) {
                runHeartbeat(heartbeatCallback);
                nextHeartbeat = now + HEARTBEAT_INTERVAL_MS * 1_000_000L;
            }
            JSONObject payload = new JSONObject();
            payload.put("TaskId", new BigInteger(taskId));
            JSONObject data = responseData(doRequest(ACTION_QUERY_TASK, payload.toJSONString(), properties));
            Integer status = data.getInteger("Status");
            if (Objects.equals(status, STATUS_SUCCEEDED)) {
                return normalizeResult(data);
            }
            if (Objects.equals(status, STATUS_FAILED)) {
                String error = StrUtil.blankToDefault(
                        data.getString("ErrorMsg"),
                        Messages.get(
                                "error.application_core.media.provider.impl.tencent_asr_speech_recognition_client.11"));
                log.error(Messages.get(
                        "log.application_core.media.provider.impl.tencent_asr_speech_recognition_client.5",
                        taskId,
                        error));
                throw new ServiceException(Messages.get(
                        "error.application_core.media.provider.impl.tencent_asr_speech_recognition_client.3"));
            }
            if (!Objects.equals(status, STATUS_WAITING) && !Objects.equals(status, STATUS_PROCESSING)) {
                log.error(Messages.get(
                        "log.application_core.media.provider.impl.tencent_asr_speech_recognition_client.6",
                        taskId,
                        status));
                throw new ServiceException(Messages.get(
                        "error.application_core.media.provider.impl.tencent_asr_speech_recognition_client.5"));
            }
            sleep(POLL_INTERVAL_MS);
        }
        log.error(Messages.get(
                "log.application_core.media.provider.impl.tencent_asr_speech_recognition_client.7",
                taskId,
                properties.getTimeoutSeconds()));
        throw new ServiceException(
                Messages.get("error.application_core.media.provider.impl.tencent_asr_speech_recognition_client.6"));
    }

    SpeechRecognitionResult normalizeResult(JSONObject data) {
        SpeechRecognitionResult result = new SpeechRecognitionResult();
        result.setText(data.getString("Result"));
        result.setDurationSeconds(data.getDouble("AudioDuration"));
        List<TimedSubtitleCue> cues = normalizeDetails(data.getJSONArray("ResultDetail"));
        if (CollectionUtil.isEmpty(cues)) {
            cues = normalizePlainResult(data.getString("Result"));
        }
        if (CollectionUtil.isEmpty(cues)) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.tencent_asr_speech_recognition_client.8",
                    data.getString("TaskId"),
                    data.getDouble("AudioDuration"),
                    StrUtil.length(data.getString("Result"))));
        }
        result.setCues(cues);
        return result;
    }

    private List<TimedSubtitleCue> normalizeDetails(JSONArray details) {
        List<TimedSubtitleCue> cues = new ArrayList<>();
        if (CollectionUtil.isEmpty(details)) {
            return cues;
        }
        for (Object item : details) {
            JSONObject detail = JSON.parseObject(JSON.toJSONString(item));
            String text = detail.getString("FinalSentence");
            Long startMs = detail.getLong("StartMs");
            Long endMs = detail.getLong("EndMs");
            if (StrUtil.isBlank(text) || Objects.isNull(startMs) || Objects.isNull(endMs) || endMs <= startMs) {
                continue;
            }
            TimedSubtitleCue cue = new TimedSubtitleCue();
            cue.setStartSeconds(Math.max(startMs, 0L) / 1000D);
            cue.setEndSeconds(Math.max(endMs, startMs) / 1000D);
            cue.setText(text.trim());
            cue.setSpeaker(resolveSpeaker(detail));
            cue.setSource("ASR");
            cues.add(cue);
        }
        return cues;
    }

    private List<TimedSubtitleCue> normalizePlainResult(String raw) {
        List<TimedSubtitleCue> cues = new ArrayList<>();
        if (StrUtil.isBlank(raw)) {
            return cues;
        }
        for (String line : raw.split("\\R")) {
            Matcher matcher = RESULT_LINE.matcher(line.trim());
            if (!matcher.matches()) {
                continue;
            }
            double start = Double.parseDouble(matcher.group(1));
            double end = Double.parseDouble(matcher.group(2));
            String text = matcher.group(3).trim();
            if (StrUtil.isBlank(text) || end <= start) {
                continue;
            }
            TimedSubtitleCue cue = new TimedSubtitleCue();
            cue.setStartSeconds(Math.max(start, 0D));
            cue.setEndSeconds(end);
            cue.setText(text);
            cue.setSource("ASR");
            cues.add(cue);
        }
        return cues;
    }

    private String resolveSpeaker(JSONObject detail) {
        String roleName = detail.getString("SpeakerRoleName");
        if (StrUtil.isNotBlank(roleName)) {
            return roleName.trim();
        }
        Integer speakerId = detail.getInteger("SpeakerId");
        return Objects.isNull(speakerId) ? null : "speaker_" + speakerId;
    }

    private JSONObject responseData(String raw) {
        JSONObject root;
        try {
            root = JSON.parseObject(raw);
        } catch (Exception ex) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.tencent_asr_speech_recognition_client.9",
                    StrUtil.length(raw)));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.tencent_asr_speech_recognition_client.7"));
        }
        JSONObject response = root.getJSONObject("Response");
        if (Objects.isNull(response)) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.tencent_asr_speech_recognition_client.10",
                    StrUtil.length(raw)));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.tencent_asr_speech_recognition_client.7"));
        }
        JSONObject error = response.getJSONObject("Error");
        if (Objects.nonNull(error)) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.tencent_asr_speech_recognition_client.11",
                    error.getString("Code"),
                    error.getString("Message")));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.tencent_asr_speech_recognition_client.8"));
        }
        JSONObject data = response.getJSONObject("Data");
        if (Objects.isNull(data)) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.tencent_asr_speech_recognition_client.12",
                    StrUtil.length(raw)));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.tencent_asr_speech_recognition_client.7"));
        }
        return data;
    }

    private String doRequest(String action, String payload, TencentAsrProperties properties) {
        long timestamp = System.currentTimeMillis() / 1000L;
        Map<String, String> headers = TencentCloudTc3Signer.buildHeaders(
                ASR_SERVICE,
                ASR_HOST,
                action,
                ASR_VERSION,
                properties.getRegion(),
                payload,
                properties.getSecretId(),
                properties.getSecretKey(),
                timestamp);
        try (HttpResponse response = HttpRequest.post(ASR_ENDPOINT)
                .addHeaders(headers)
                .body(payload)
                .timeout(HTTP_TIMEOUT_MS)
                .execute()) {
            return response.body();
        } catch (Exception ex) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.tencent_asr_speech_recognition_client.13",
                    action,
                    ex.getMessage()));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.tencent_asr_speech_recognition_client.9"));
        }
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.error(
                    Messages.get("log.application_core.media.provider.impl.tencent_asr_speech_recognition_client.14"));
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.tencent_asr_speech_recognition_client.10"));
        }
    }

    private void runHeartbeat(Runnable heartbeatCallback) {
        if (heartbeatCallback != null) {
            heartbeatCallback.run();
        }
    }
}
