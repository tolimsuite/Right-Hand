package cn.tolim.righthand.canvas.error;

import cn.tolim.righthand.communal.error.ErrorCode;
import cn.tolim.righthand.communal.error.ErrorMessageResolver;
import cn.tolim.righthand.communal.error.HttpStatus;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CanvasErrorCodeTest {

    @Test
    void codesAreValidAndUniqueWithinTheCanvasDomain() {
        Set<String> codes = new HashSet<>();
        Set<Integer> numbers = new HashSet<>();
        for (CanvasErrorCode errorCode : CanvasErrorCode.values()) {
            ErrorCode.validate(errorCode);
            assertTrue(codes.add(errorCode.code()), "duplicate code: " + errorCode.code());
            assertTrue(numbers.add(errorCode.number()), "duplicate number: " + errorCode.number());
            assertTrue(errorCode.code().matches("CANVAS_\\d{4}"));
            assertTrue(errorCode.number() >= 2000 && errorCode.number() <= 2999);
        }
    }

    @Test
    void mapsCodesToHttpStatuses() {
        assertEquals(HttpStatus.CONFLICT, CanvasErrorCode.VERSION_CONFLICT.httpStatus());
        assertEquals(HttpStatus.CONFLICT, CanvasErrorCode.PRECONDITION_FAILED.httpStatus());
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, CanvasErrorCode.UNKNOWN_OPERATION_TYPE.httpStatus());
        assertEquals(HttpStatus.BAD_REQUEST, CanvasErrorCode.INVALID_OPERATION_BATCH.httpStatus());
        assertEquals(HttpStatus.NOT_FOUND, CanvasErrorCode.CANVAS_NOT_FOUND.httpStatus());
        assertEquals(HttpStatus.NOT_FOUND, CanvasErrorCode.SNAPSHOT_NOT_FOUND.httpStatus());
        assertEquals(HttpStatus.GONE, CanvasErrorCode.SHARE_EXPIRED.httpStatus());
        assertEquals(HttpStatus.NOT_FOUND, CanvasErrorCode.UPLOAD_SESSION_NOT_FOUND.httpStatus());
        assertEquals(HttpStatus.BAD_REQUEST, CanvasErrorCode.UPLOAD_CHUNK_INVALID.httpStatus());
        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, CanvasErrorCode.UPLOAD_TOO_LARGE.httpStatus());
        assertEquals(HttpStatus.CONFLICT, CanvasErrorCode.LEASE_HELD_BY_OTHER.httpStatus());
        assertEquals(HttpStatus.NOT_FOUND, CanvasErrorCode.LEASE_NOT_FOUND.httpStatus());
        assertEquals(HttpStatus.GONE, CanvasErrorCode.LEASE_EXPIRED.httpStatus());
    }

    @Test
    void messagesResolveFromTheCanvasBundlePerLocale() {
        for (Locale locale : List.of(Locale.SIMPLIFIED_CHINESE, Locale.ENGLISH)) {
            ResourceBundle bundle = ResourceBundle.getBundle("i18n.canvas.messages", locale);
            for (CanvasErrorCode errorCode : CanvasErrorCode.values()) {
                assertTrue(bundle.containsKey(errorCode.messageKey()),
                        "missing " + errorCode.messageKey() + " for " + locale);
            }
        }
        assertEquals("画布版本冲突：期望版本 3，实际版本 4", ErrorMessageResolver.DEFAULT.resolve(
                Locale.SIMPLIFIED_CHINESE, CanvasErrorCode.VERSION_CONFLICT, 3, 4));
        assertEquals("Canvas version conflict: expected 3, actual 4", ErrorMessageResolver.DEFAULT.resolve(
                Locale.ENGLISH, CanvasErrorCode.VERSION_CONFLICT, 3, 4));
        assertEquals("画布不存在：abc", ErrorMessageResolver.DEFAULT.resolve(
                Locale.SIMPLIFIED_CHINESE, CanvasErrorCode.CANVAS_NOT_FOUND, "abc"));
        assertEquals("Canvas not found: abc", ErrorMessageResolver.DEFAULT.resolve(
                Locale.ENGLISH, CanvasErrorCode.CANVAS_NOT_FOUND, "abc"));
        assertEquals("画布历史版本不存在：abc 版本 3", ErrorMessageResolver.DEFAULT.resolve(
                Locale.SIMPLIFIED_CHINESE, CanvasErrorCode.SNAPSHOT_NOT_FOUND, "abc", 3));
        assertEquals("Canvas history version not found: abc version 3", ErrorMessageResolver.DEFAULT.resolve(
                Locale.ENGLISH, CanvasErrorCode.SNAPSHOT_NOT_FOUND, "abc", 3));
        assertEquals("画布分享链接已过期：abc", ErrorMessageResolver.DEFAULT.resolve(
                Locale.SIMPLIFIED_CHINESE, CanvasErrorCode.SHARE_EXPIRED, "abc"));
        assertEquals("Canvas share link has expired: abc", ErrorMessageResolver.DEFAULT.resolve(
                Locale.ENGLISH, CanvasErrorCode.SHARE_EXPIRED, "abc"));
        assertEquals("上传会话不存在：abc", ErrorMessageResolver.DEFAULT.resolve(
                Locale.SIMPLIFIED_CHINESE, CanvasErrorCode.UPLOAD_SESSION_NOT_FOUND, "abc"));
        assertEquals("Upload session not found: abc", ErrorMessageResolver.DEFAULT.resolve(
                Locale.ENGLISH, CanvasErrorCode.UPLOAD_SESSION_NOT_FOUND, "abc"));
        assertEquals("上传分片不合法：2", ErrorMessageResolver.DEFAULT.resolve(
                Locale.SIMPLIFIED_CHINESE, CanvasErrorCode.UPLOAD_CHUNK_INVALID, 2));
        assertEquals("Invalid upload chunk: 2", ErrorMessageResolver.DEFAULT.resolve(
                Locale.ENGLISH, CanvasErrorCode.UPLOAD_CHUNK_INVALID, 2));
        assertEquals("上传内容超出大小限制：9", ErrorMessageResolver.DEFAULT.resolve(
                Locale.SIMPLIFIED_CHINESE, CanvasErrorCode.UPLOAD_TOO_LARGE, 9));
        assertEquals("Upload exceeds the size limit: 9", ErrorMessageResolver.DEFAULT.resolve(
                Locale.ENGLISH, CanvasErrorCode.UPLOAD_TOO_LARGE, 9));
        assertEquals("画布节点已被其他编辑者持有：abc（持有者 sub-2）", ErrorMessageResolver.DEFAULT.resolve(
                Locale.SIMPLIFIED_CHINESE, CanvasErrorCode.LEASE_HELD_BY_OTHER, "abc", "sub-2"));
        assertEquals("Canvas node is held by another editor: abc (holder sub-2)",
                ErrorMessageResolver.DEFAULT.resolve(
                        Locale.ENGLISH, CanvasErrorCode.LEASE_HELD_BY_OTHER, "abc", "sub-2"));
        assertEquals("编辑租约已过期：abc", ErrorMessageResolver.DEFAULT.resolve(
                Locale.SIMPLIFIED_CHINESE, CanvasErrorCode.LEASE_EXPIRED, "abc"));
    }
}
