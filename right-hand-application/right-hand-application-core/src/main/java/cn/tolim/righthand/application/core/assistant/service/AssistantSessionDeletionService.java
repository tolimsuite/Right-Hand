package cn.tolim.righthand.application.core.assistant.service;

import cn.tolim.righthand.application.core.assistant.error.AssistantServiceException;
import cn.tolim.righthand.application.core.runtime.domain.RuntimeRunLifecycle;
import cn.tolim.righthand.communal.config.RightHandAppConfig;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.core.*;
import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.sql.*;
import java.util.*;
import java.util.zip.GZIPOutputStream;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
public class AssistantSessionDeletionService {
    private final AssistantCoreService access;
    private final JdbcTemplate jdbc;
    private static final String RUNS = "select id from right_hand_runtime_run where session_id=?";
    private static final String INPUTS =
            "select id from right_hand_runtime_input_request where run_id in (" + RUNS + ")";
    private static final LinkedHashMap<String, String> TABLES = new LinkedHashMap<>();

    static {
        TABLES.put("right_hand_chat_session", "id=?");
        TABLES.put("right_hand_chat_message", "session_id=?");
        TABLES.put(
                "right_hand_chat_message_part",
                "message_id in (select id from right_hand_chat_message where session_id=?)");
        TABLES.put("right_hand_runtime_run", "session_id=?");
        for (String table : List.of(
                "right_hand_runtime_run_step",
                "right_hand_runtime_plan",
                "right_hand_runtime_approval",
                "right_hand_runtime_input_request")) TABLES.put(table, "run_id in (" + RUNS + ")");
        TABLES.put("right_hand_runtime_input_draft", "input_request_id in (" + INPUTS + ")");
        TABLES.put("right_hand_runtime_input_view", "input_request_id in (" + INPUTS + ")");
        for (String table :
                List.of("right_hand_runtime_event", "right_hand_runtime_command", "right_hand_runtime_replan_intent"))
            TABLES.put(table, "session_id=?");
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> delete(Long userId, Long sessionId, long expectedRevision, String requestKey)
            throws Exception {
        Path directory = Path.of(RightHandAppConfig.getPrivateProfile(), "assistant-sessions", userId.toString())
                .toAbsolutePath()
                .normalize();
        String operation = HexFormat.of()
                .formatHex(MessageDigest.getInstance("SHA-256")
                        .digest((sessionId + ":" + expectedRevision + ":" + requestKey)
                                .getBytes(StandardCharsets.UTF_8)));
        Path archive = directory.resolve(sessionId + "-" + operation + ".json.gz");
        cn.tolim.righthand.application.core.assistant.domain.RightHandAssistantSession session;
        try {
            session = access.authorizeSession(userId, sessionId, true);
        } catch (AssistantServiceException missing) {
            if ("ASSISTANT_SESSION_NOT_FOUND".equals(missing.getErrorCode())
                    && Files.isRegularFile(archive, LinkOption.NOFOLLOW_LINKS))
                return result(sessionId, operation, true);
            throw missing;
        }
        if (!Objects.equals(session.getStateRevision(), expectedRevision))
            throw failure(
                    "ASSISTANT_SESSION_REVISION_CONFLICT",
                    Messages.get("error.application_core.assistant.service.assistant_session_deletion_service.3"));
        Integer running = new NamedParameterJdbcTemplate(jdbc)
                .queryForObject(
                        "select count(*) from right_hand_runtime_run where session_id=:sessionId and (status not in (:terminalStatuses) or lease_until>now(3))",
                        Map.of("sessionId", sessionId, "terminalStatuses", RuntimeRunLifecycle.TERMINAL_STATUSES),
                        Integer.class);
        if (running != null && running > 0)
            throw failure(
                    "ASSISTANT_SESSION_DELETE_BUSY",
                    Messages.get("error.application_core.assistant.service.assistant_session_deletion_service.4"));
        Integer pending = jdbc.queryForObject(
                "select count(*) from right_hand_media_task where status not in ('SUCCEEDED','FAILED','CANCELLED') and (biz_task_type='ASSISTANT_RUNTIME_STEP' and biz_task_id in (select id from right_hand_runtime_run_step where run_id in ("
                        + RUNS
                        + ")) or id in (select l.media_task_id from right_hand_skill_run_task_link l join right_hand_runtime_run_step s on s.child_run_id=l.run_id where s.run_id in ("
                        + RUNS + ")))",
                Integer.class,
                sessionId,
                sessionId);
        if (pending != null && pending > 0)
            throw failure(
                    "ASSISTANT_SESSION_DELETE_BUSY",
                    Messages.get("error.application_core.assistant.service.assistant_session_deletion_service.5"));
        try {
            cn.tolim.righthand.communal.storage.LocalStorageMigration.validateRoot(directory.toString());
            if (directory.startsWith(
                    Path.of(RightHandAppConfig.getProfile()).toAbsolutePath().normalize()))
                throw new IOException(
                        Messages.get("error.application_core.assistant.service.assistant_session_deletion_service.1"));
            Files.createDirectories(directory);
            if (Files.getFileStore(directory).supportsFileAttributeView("posix"))
                Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("rwx------"));
            if (!Files.exists(archive, LinkOption.NOFOLLOW_LINKS))
                writeArchive(directory, archive, userId, sessionId, expectedRevision);
        } catch (IOException | UncheckedIOException failure) {
            log.warn("Assistant session archive failed, session={}, owner={}", sessionId, userId, failure);
            throw new AssistantServiceException(
                    500,
                    "ASSISTANT_SESSION_ARCHIVE_FAILED",
                    Messages.get("error.application_core.assistant.service.assistant_session_deletion_service.2"),
                    null);
        }
        for (String table : List.of(
                "right_hand_chat_message_part",
                "right_hand_runtime_input_draft",
                "right_hand_runtime_input_view",
                "right_hand_runtime_event",
                "right_hand_runtime_command",
                "right_hand_runtime_replan_intent",
                "right_hand_chat_message"))
            jdbc.update("delete from " + table + " where " + TABLES.get(table), sessionId);
        jdbc.update("delete from right_hand_chat_session where id=? and user_id=?", sessionId, userId);
        return result(sessionId, operation, false);
    }

    private void writeArchive(Path directory, Path archive, Long userId, Long sessionId, long revision)
            throws Exception {
        Path temp = Files.createTempFile(directory, ".session-archive-", ".tmp");
        try {
            if (Files.getFileStore(temp).supportsFileAttributeView("posix"))
                Files.setPosixFilePermissions(temp, PosixFilePermissions.fromString("rw-------"));
            try (FileOutputStream file = new FileOutputStream(temp.toFile());
                    GZIPOutputStream gzip = new GZIPOutputStream(file);
                    JsonGenerator json = new JsonFactory().createGenerator(gzip)) {
                json.writeStartObject();
                json.writeStringField("format", "right-hand-assistant-session/v1");
                json.writeNumberField("ownerId", userId);
                json.writeNumberField("sessionId", sessionId);
                json.writeNumberField("revision", revision);
                json.writeObjectFieldStart("tables");
                for (var table : TABLES.entrySet()) {
                    json.writeArrayFieldStart(table.getKey());
                    jdbc.query(
                            connection -> {
                                PreparedStatement statement = connection.prepareStatement(
                                        "select * from " + table.getKey() + " where " + table.getValue(),
                                        ResultSet.TYPE_FORWARD_ONLY,
                                        ResultSet.CONCUR_READ_ONLY);
                                statement.setObject(1, sessionId);
                                statement.setFetchSize(Integer.MIN_VALUE);
                                return statement;
                            },
                            (RowCallbackHandler) row -> {
                                try {
                                    json.writeStartObject();
                                    ResultSetMetaData columns = row.getMetaData();
                                    for (int i = 1; i <= columns.getColumnCount(); i++) {
                                        json.writeFieldName(columns.getColumnLabel(i));
                                        Object value = row.getObject(i);
                                        if (value == null) json.writeNull();
                                        else if (value instanceof Number n) json.writeNumber(n.toString());
                                        else if (value instanceof Boolean b) json.writeBoolean(b);
                                        else if (value instanceof byte[] bytes) json.writeBinary(bytes);
                                        else json.writeString(value.toString());
                                    }
                                    json.writeEndObject();
                                } catch (IOException error) {
                                    throw new java.io.UncheckedIOException(error);
                                }
                            });
                    json.writeEndArray();
                }
                json.writeEndObject();
                json.writeEndObject();
                json.flush();
                gzip.finish();
                gzip.flush();
                file.getFD().sync();
            }
            Files.move(temp, archive, StandardCopyOption.ATOMIC_MOVE);
            if (!System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("windows"))
                try (FileChannel channel = FileChannel.open(directory, StandardOpenOption.READ)) {
                    channel.force(true);
                }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static Map<String, Object> result(Long session, String key, boolean replay) {
        return Map.of(
                "sessionId",
                session.toString(),
                "deleted",
                true,
                "archived",
                true,
                "archiveKey",
                key,
                "replayed",
                replay,
                "executionRecordsPreserved",
                true);
    }

    private static AssistantServiceException failure(String code, String message) {
        return new AssistantServiceException(409, code, message, null);
    }
}
